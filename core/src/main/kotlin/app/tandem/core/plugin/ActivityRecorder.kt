// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.plugin

import app.tandem.core.data.ActivityDao
import app.tandem.core.data.ActivityEntity
import app.tandem.core.data.SettingsStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Notes that a packet was sent to or handled for a device. Only the type is passed: never the body. */
fun interface ActivityRecorder {
    fun record(
        deviceId: String,
        packetType: String,
        outgoing: Boolean,
    )

    companion object {
        val None: ActivityRecorder = ActivityRecorder { _, _, _ -> }

        /** `kdeconnect.sms.messages` belongs to the plugin `sms`. */
        fun pluginOf(packetType: String): String = packetType.removePrefix("kdeconnect.").substringBefore('.')
    }
}

/**
 * Writes the activity log. Chatty plugins (pointer, presenter, battery, media, volume) are left
 * out, a repeat of the same packet within [COALESCE_MS] is skipped, and old rows are pruned.
 */
@Singleton
class RoomActivityRecorder
    @Inject
    constructor(
        private val dao: ActivityDao,
        settings: SettingsStore,
    ) : ActivityRecorder {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val enabled: StateFlow<Boolean> =
            settings.activityLogEnabled.stateIn(scope, SharingStarted.Eagerly, true)
        private val lastSeen = HashMap<String, Long>()
        private var sinceTrim = 0

        override fun record(
            deviceId: String,
            packetType: String,
            outgoing: Boolean,
        ) {
            if (!enabled.value) return
            val plugin = ActivityRecorder.pluginOf(packetType)
            if (plugin in QUIET_PLUGINS) return
            val now = System.currentTimeMillis()
            if (!shouldWrite("$deviceId|$packetType|$outgoing", now)) return
            scope.launch {
                dao.insert(ActivityEntity(0, deviceId, plugin, packetType, outgoing, now))
                if (countAndCheckTrim()) {
                    dao.deleteOlderThan(now - RETENTION_MS)
                    dao.trimTo(MAX_ROWS)
                }
            }
        }

        @Synchronized
        private fun shouldWrite(
            key: String,
            now: Long,
        ): Boolean {
            val previous = lastSeen[key]
            if (previous != null && now - previous < COALESCE_MS) return false
            lastSeen[key] = now
            return true
        }

        @Synchronized
        private fun countAndCheckTrim(): Boolean {
            sinceTrim++
            if (sinceTrim < TRIM_EVERY) return false
            sinceTrim = 0
            return true
        }

        companion object {
            const val MAX_ROWS = 5_000
            const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
            const val COALESCE_MS = 2_000L
            private const val TRIM_EVERY = 100
            private val QUIET_PLUGINS = setOf("mousepad", "presenter", "battery", "mpris", "systemvolume")
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ActivityModule {
    @Binds
    abstract fun recorder(impl: RoomActivityRecorder): ActivityRecorder
}
