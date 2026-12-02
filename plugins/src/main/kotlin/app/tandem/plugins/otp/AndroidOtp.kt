// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.otp

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.tandem.core.data.SettingsStore
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.PeerSender
import dagger.Lazy
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the user's choices from the settings store at the moment a code arrives. */
@Singleton
class StoreOtpConfig
    @Inject
    constructor(
        private val settings: SettingsStore,
    ) : OtpConfigSource {
        override suspend fun current(): OtpConfig =
            OtpConfig(
                enabled = settings.otpEnabled.first(),
                sms = settings.otpSms.first(),
                apps = settings.otpApps.first(),
                targets = settings.otpTargets.first(),
                autoClear = settings.otpAutoClear.first(),
            )
    }

/** Posts "Code sent to <laptop>" with an Undo action. The code itself never appears in the notification. */
@Singleton
class AndroidOtpNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val deviceManager: Lazy<DeviceManager>,
    ) : OtpNotifier {
        // The POST_NOTIFICATIONS check below covers the notify call, which lint cannot see through.
        @SuppressLint("MissingPermission")
        override fun sent(deviceIds: List<String>) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "One-time codes", NotificationManager.IMPORTANCE_LOW),
                )
            }
            val states = deviceManager.get().deviceStates.value
            val names = deviceIds.map { id -> states.firstOrNull { it.deviceId == id }?.name ?: id }
            val undo =
                PendingIntent.getBroadcast(
                    context,
                    0,
                    Intent(context, OtpUndoReceiver::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val notification =
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle("Code sent to ${names.joinToString()}")
                    .setContentText("Tap Undo to clear the laptop clipboard")
                    .setTimeoutAfter(TIMEOUT_MS)
                    .setAutoCancel(true)
                    .addAction(0, "Undo", undo)
                    .build()
            manager.notify(NOTIFICATION_ID, notification)
        }

        companion object {
            const val CHANNEL_ID = "otp"
            const val NOTIFICATION_ID = 2003
            private const val TIMEOUT_MS = 60_000L
            private const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        }
    }

/** The Undo button of the "Code sent" notification. */
@AndroidEntryPoint
class OtpUndoReceiver : BroadcastReceiver() {
    @Inject lateinit var relay: OtpRelay

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                relay.undo()
                NotificationManagerCompat.from(context).cancel(AndroidOtpNotifier.NOTIFICATION_ID)
            } finally {
                pending.finish()
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object OtpModule {
    @Provides
    @Singleton
    fun relay(
        config: StoreOtpConfig,
        // Lazy: PeerSender is the DeviceManager.
        peers: Lazy<PeerSender>,
        devices: Lazy<DeviceManager>,
        notifier: AndroidOtpNotifier,
    ): OtpRelay =
        OtpRelay(
            config = config,
            peers =
                object : PeerSender {
                    override suspend fun sendPacket(
                        deviceId: String,
                        packet: app.tandem.protocol.NetworkPacket,
                    ): Boolean = peers.get().sendPacket(deviceId, packet)
                },
            connectedDevices = {
                devices.get().deviceStates.value.filter { it.paired && it.reachable }.map { it.deviceId }
            },
            notifier = notifier,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
}
