// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.policy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.os.BatteryManager
import android.os.PowerManager
import app.tandem.core.data.SettingsStore
import app.tandem.core.plugin.SendPolicy
import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the user chose for pausing background sync. Off until the user turns it on. */
data class SyncPolicyConfig(
    val enabled: Boolean = false,
    /** Pause below this battery percent while not charging. Zero means never. */
    val batteryThreshold: Int = DEFAULT_THRESHOLD,
    val pauseOnBatterySaver: Boolean = true,
    val pauseOnMetered: Boolean = false,
    /** The user's manual Battery saver mode. Works even when [enabled] is false. */
    val manualSaver: Boolean = false,
) {
    companion object {
        const val DEFAULT_THRESHOLD = 15
    }
}

/** The phone state the rules look at. */
data class PowerState(
    val batteryPercent: Int,
    val charging: Boolean,
    val batterySaver: Boolean,
    val metered: Boolean,
)

enum class PauseReason { LOW_BATTERY, BATTERY_SAVER, METERED, MANUAL }

/**
 * Which packets pause, and when. Only background syncs are gated: notifications and the clipboard
 * sent when a link opens. Things the user starts (a clipboard send, a share, a run command) and
 * one-time codes always go out.
 */
object SyncRules {
    val GATED: Set<String> = setOf(PacketTypes.NOTIFICATION, PacketTypes.CLIPBOARD_CONNECT)

    /** Manual Battery saver also stops the battery and text sync. */
    val SAVER_GATED: Set<String> = GATED + setOf(PacketTypes.BATTERY, PacketTypes.SMS_MESSAGES)

    fun gates(
        type: String,
        reason: PauseReason,
    ): Boolean = if (reason == PauseReason.MANUAL) type in SAVER_GATED else type in GATED

    fun reason(
        config: SyncPolicyConfig,
        state: PowerState,
    ): PauseReason? =
        when {
            config.manualSaver -> PauseReason.MANUAL
            !config.enabled -> null
            config.batteryThreshold > 0 && !state.charging && state.batteryPercent < config.batteryThreshold ->
                PauseReason.LOW_BATTERY
            config.pauseOnBatterySaver && state.batterySaver -> PauseReason.BATTERY_SAVER
            config.pauseOnMetered && state.metered -> PauseReason.METERED
            else -> null
        }
}

/** Reads the phone state and applies [SyncRules] to every outgoing packet. */
@Singleton
class SyncPolicyMonitor
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        settings: SettingsStore,
    ) : SendPolicy {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val pauseState = MutableStateFlow<PauseReason?>(null)

        /** Why background sync is paused now, or null when it is not. */
        val pause: StateFlow<PauseReason?> = pauseState.asStateFlow()

        private val config: StateFlow<SyncPolicyConfig> =
            combine(
                settings.syncPolicyEnabled,
                settings.syncBatteryThreshold,
                settings.syncPauseOnBatterySaver,
                settings.syncPauseOnMetered,
                settings.batterySaverMode,
            ) { enabled, threshold, saver, metered, manual ->
                SyncPolicyConfig(enabled, threshold, saver, metered, manual)
            }.stateIn(scope, SharingStarted.Eagerly, SyncPolicyConfig())

        init {
            val refresh =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) = update()
                }
            context.registerReceiver(
                refresh,
                IntentFilter().apply {
                    addAction(Intent.ACTION_BATTERY_CHANGED)
                    addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                },
            )
            val connectivity = context.getSystemService(ConnectivityManager::class.java)
            runCatching {
                connectivity.registerDefaultNetworkCallback(
                    object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) = update()

                        override fun onCapabilitiesChanged(
                            network: Network,
                            networkCapabilities: android.net.NetworkCapabilities,
                        ) = update()
                    },
                )
            }
            scope.launch { config.collect { update() } }
        }

        private fun update() {
            pauseState.value = SyncRules.reason(config.value, readState())
        }

        private fun readState(): PowerState {
            val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging =
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val percent = if (level >= 0 && scale > 0) level * 100 / scale else 100
            return PowerState(
                batteryPercent = percent,
                charging = charging,
                batterySaver = context.getSystemService(PowerManager::class.java).isPowerSaveMode,
                metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered,
            )
        }

        override fun allows(
            deviceId: String,
            packet: NetworkPacket,
        ): Boolean {
            val pause = pauseState.value ?: return true
            return !SyncRules.gates(packet.type, pause)
        }
    }

/**
 * The manual Battery saver switch as a plain flag, so non-suspend code can check it with [on].
 * Backed by [SettingsStore.batterySaverMode].
 */
@Singleton
class BatterySaver
    @Inject
    constructor(
        settings: SettingsStore,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        val on: StateFlow<Boolean> =
            settings.batterySaverMode.stateIn(scope, SharingStarted.Eagerly, false)
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class SyncPolicyModule {
    @Binds
    @IntoSet
    abstract fun policy(impl: SyncPolicyMonitor): SendPolicy
}
