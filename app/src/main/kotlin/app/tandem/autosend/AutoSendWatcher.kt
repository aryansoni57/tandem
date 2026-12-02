// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.autosend

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.tandem.core.data.SentMediaDao
import app.tandem.core.data.SentMediaEntity
import app.tandem.core.data.SettingsStore
import app.tandem.core.policy.BatterySaver
import app.tandem.plugins.automation.ConnectedLaptops
import app.tandem.plugins.automation.PhoneState
import app.tandem.transfer.ShareActions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds new pictures in the media store and offers or sends them to the laptop. It looks again when the
 * media store changes, when a laptop connects, and when the charger or Wi-Fi changes, so a picture taken
 * while away from the laptop goes out later. The date it starts from is fixed when the feature is turned
 * on, and a table of sent pictures stops repeats.
 */
@OptIn(FlowPreview::class)
@Singleton
class AutoSendWatcher
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsStore,
        private val sent: SentMediaDao,
        private val laptops: ConnectedLaptops,
        private val phone: PhoneState,
        private val shares: ShareActions,
        private val batterySaver: BatterySaver,
    ) {
        private val requests = Channel<Unit>(Channel.CONFLATED)
        private var started = false

        // Pictures waiting for the user to say "send". Keyed by uri so a rescan does not add them twice.
        private val waiting = LinkedHashMap<String, Candidate>()

        @Synchronized
        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        requests.trySend(Unit)
                    }
                }
            context.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            scope.launch {
                combine(laptops.connectedFlow(), phone.charging, phone.ssid, settings.autoSendEnabled) { _, _, _, _ -> }
                    .collect { requests.trySend(Unit) }
            }
            scope.launch {
                requests.receiveAsFlow().debounce(DEBOUNCE_MS).collect { runCatching { scan() } }
            }
        }

        private suspend fun readConfig(): AutoSendConfig =
            AutoSendConfig(
                enabled = settings.autoSendEnabled.first(),
                folders =
                    settings.autoSendFolders.first().mapNotNull {
                            name ->
                        AutoFolder.entries.firstOrNull { it.name == name }
                    }.toSet(),
                mode = if (settings.autoSendAutomatic.first()) AutoMode.AUTOMATIC else AutoMode.ASK,
                onlyOnSsid = settings.autoSendSsid.first(),
                onlyWhileCharging = settings.autoSendOnlyWhileCharging.first(),
                deviceId = settings.autoSendDevice.first(),
            )

        private suspend fun scan() {
            if (batterySaver.on.value) return
            val config = readConfig()
            if (!config.enabled || !hasMediaAccess()) return
            val target =
                AutoSendRules.target(
                    config,
                    AutoSendState(phone.ssid.value, phone.charging.value, laptops.ids()),
                )
            if (target == null) return
            val nowSec = System.currentTimeMillis() / 1000
            val since = maxOf(settings.autoSendSinceSec.first(), nowSec - AutoSendRules.MAX_AGE_SEC)
            val found = withContext(Dispatchers.IO) { query(since) }
            val alreadySent = HashSet<String>()
            for (candidate in found) {
                if (sent.wasSent(candidate.uri, target, candidate.size)) alreadySent += candidate.uri
            }
            val picked =
                AutoSendRules.select(found, config, since, nowSec) { it.uri in alreadySent }
            if (picked.isEmpty()) return
            when (config.mode) {
                AutoMode.AUTOMATIC -> send(target, picked)
                AutoMode.ASK -> {
                    synchronized(waiting) { picked.forEach { waiting.putIfAbsent(it.uri, it) } }
                    notifyWaiting()
                }
            }
        }

        /** The "Send to laptop" button of the notice. */
        suspend fun sendWaiting() {
            val config = readConfig()
            val target =
                AutoSendRules.target(
                    config.copy(enabled = true, onlyOnSsid = null, onlyWhileCharging = false),
                    AutoSendState(null, true, laptops.ids()),
                )
                    ?: return
            val pictures = synchronized(waiting) { waiting.values.toList().also { waiting.clear() } }
            if (pictures.isNotEmpty()) send(target, pictures)
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }

        /** The notice was swiped away: forget what it offered, so only newer pictures are offered next. */
        fun dismissWaiting() {
            synchronized(waiting) { waiting.clear() }
        }

        private suspend fun send(
            deviceId: String,
            pictures: List<Candidate>,
        ) {
            val count = shares.sendFiles(deviceId, pictures.map { Uri.parse(it.uri) })
            if (count == 0) return
            val now = System.currentTimeMillis()
            pictures.forEach { sent.upsert(SentMediaEntity(it.uri, deviceId, it.size, now)) }
            sent.deleteOlderThan(now - RETENTION_MS)
        }

        // The POST_NOTIFICATIONS check below covers the notify call, which lint cannot see through.
        @SuppressLint("MissingPermission")
        private fun notifyWaiting() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "New pictures", NotificationManager.IMPORTANCE_LOW),
                )
            }
            val count = synchronized(waiting) { waiting.size }
            if (count == 0) return
            val send =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, AutoSendReceiver::class.java).setAction(AutoSendReceiver.ACTION_SEND),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val dismissed =
                PendingIntent.getBroadcast(
                    context,
                    1,
                    Intent(context, AutoSendReceiver::class.java).setAction(AutoSendReceiver.ACTION_DISMISS),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val notification =
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_gallery)
                    .setContentTitle(if (count == 1) "1 new picture" else "$count new pictures")
                    .setContentText("Send to your laptop?")
                    .setAutoCancel(true)
                    .setDeleteIntent(dismissed)
                    .addAction(0, "Send to laptop", send)
                    .build()
            manager.notify(NOTIFICATION_ID, notification)
        }

        private fun hasMediaAccess(): Boolean =
            MediaAccess.permissions().any {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }

        private fun query(sinceSec: Long): List<Candidate> {
            val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val pathColumn =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.RELATIVE_PATH
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.DATA
                }
            val projection =
                arrayOf(
                    MediaStore.Images.Media._ID,
                    MediaStore.Images.Media.DISPLAY_NAME,
                    MediaStore.Images.Media.DATE_ADDED,
                    MediaStore.Images.Media.SIZE,
                    pathColumn,
                )
            val out = mutableListOf<Candidate>()
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Images.Media.DATE_ADDED} > ?",
                arrayOf(sinceSec.toString()),
                "${MediaStore.Images.Media.DATE_ADDED} ASC",
            )?.use { cursor ->
                while (cursor.moveToNext() && out.size < QUERY_LIMIT) {
                    val path = cursor.getString(4)
                    out +=
                        Candidate(
                            uri = ContentUris.withAppendedId(collection, cursor.getLong(0)).toString(),
                            name = cursor.getString(1).orEmpty(),
                            relativePath =
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) path else relativeOf(path),
                            dateAddedSec = cursor.getLong(2),
                            size = cursor.getLong(3),
                        )
                }
            }
            return out
        }

        /** Android 9 and older give a full path: keep the part after the storage root, up to the file name. */
        private fun relativeOf(fullPath: String?): String? =
            fullPath?.substringAfter("/storage/emulated/0/", "")?.substringBeforeLast('/', "")?.let { "$it/" }

        private companion object {
            const val DEBOUNCE_MS = 3_000L
            const val QUERY_LIMIT = 200
            const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
            const val CHANNEL_ID = "autosend"
            const val NOTIFICATION_ID = 2005
            const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        }
    }

/** The permissions that let the app see pictures, by Android version. Any one is enough to find some. */
object MediaAccess {
    fun permissions(): List<String> =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                listOf("android.permission.READ_MEDIA_IMAGES", "android.permission.READ_MEDIA_VISUAL_USER_SELECTED")
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf("android.permission.READ_MEDIA_IMAGES")
            else -> listOf("android.permission.READ_EXTERNAL_STORAGE")
        }
}
