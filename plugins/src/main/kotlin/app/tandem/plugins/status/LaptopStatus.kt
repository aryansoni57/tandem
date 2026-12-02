// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.status

import app.tandem.core.data.SettingsStore
import app.tandem.core.device.BatteryState
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.DeviceState
import app.tandem.core.device.PeerStateStore
import app.tandem.core.policy.BatterySaver
import app.tandem.plugins.lockdevice.LockDeviceState
import app.tandem.plugins.mpris.MprisNowPlaying
import app.tandem.plugins.mpris.MprisState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** What the phone knows about one paired laptop. A null field means the laptop has not said. */
data class LaptopStatus(
    val deviceId: String,
    val name: String,
    val connected: Boolean,
    val batteryPercent: Int?,
    val charging: Boolean?,
    val locked: Boolean?,
    /** "Title - Artist" while something plays or is paused on the laptop. */
    val nowPlaying: String?,
    val playing: Boolean,
) {
    companion object {
        /**
         * The status of the laptop to show: the first connected paired device, else the first paired
         * one. Null when nothing is paired. Data from a disconnected laptop is not shown.
         */
        fun pick(
            devices: List<DeviceState>,
            batteries: Map<String, BatteryState>,
            locks: Map<String, Boolean>,
            media: MprisNowPlaying?,
        ): LaptopStatus? {
            val paired = devices.filter { it.paired }
            val device = paired.firstOrNull { it.reachable } ?: paired.firstOrNull() ?: return null
            if (!device.reachable) {
                return LaptopStatus(device.deviceId, device.name, false, null, null, null, null, false)
            }
            val battery = batteries[device.deviceId]
            val track = media?.takeIf { it.deviceId == device.deviceId }
            return LaptopStatus(
                deviceId = device.deviceId,
                name = device.name,
                connected = true,
                batteryPercent = battery?.level,
                charging = battery?.charging,
                locked = locks[device.deviceId],
                nowPlaying =
                    track?.let { listOf(it.title, it.artist).filter(String::isNotBlank).joinToString(" - ") }
                        ?.takeIf { it.isNotEmpty() },
                playing = track?.isPlaying == true,
            )
        }
    }
}

/** The laptop's status as one flow, for the widget and the alert. */
@Singleton
class LaptopStatusRepository
    @Inject
    constructor(
        devices: DeviceManager,
        peerState: PeerStateStore,
        lock: LockDeviceState,
        mpris: MprisState,
    ) {
        val status: Flow<LaptopStatus?> =
            combine(devices.deviceStates, peerState.batteries, lock.states, mpris.nowPlaying) { d, b, l, m ->
                LaptopStatus.pick(d, b, l, m)
            }.distinctUntilChanged()
    }

/**
 * Tells when to warn about a low laptop battery. It warns once per drop: after a warning it stays
 * quiet until the laptop charges or the level climbs [HYSTERESIS] points past the threshold.
 */
class BatteryAlertTracker(private val threshold: () -> Int) {
    private val warned = HashSet<String>()

    @Synchronized
    fun shouldWarn(
        deviceId: String,
        level: Int,
        charging: Boolean,
    ): Boolean {
        val limit = threshold()
        if (charging || level >= limit + HYSTERESIS) {
            warned -= deviceId
            return false
        }
        if (level >= limit) return false
        return warned.add(deviceId)
    }

    companion object {
        const val HYSTERESIS = 5
    }
}

/** Shows the low-battery warning. */
fun interface LaptopAlertNotifier {
    fun lowBattery(
        deviceName: String,
        percent: Int,
    )
}

/** Watches the laptop's battery and warns when it runs low. Off until the user turns it on. */
@Singleton
class LaptopBatteryAlerts
    @Inject
    constructor(
        private val repository: LaptopStatusRepository,
        private val settings: SettingsStore,
        private val notifier: LaptopAlertNotifier,
        private val batterySaver: BatterySaver,
    ) {
        private var started = false
        private val tracker = BatteryAlertTracker { lastThreshold }

        @Volatile private var lastThreshold = DEFAULT_THRESHOLD

        @Synchronized
        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            scope.launch {
                repository.status.collect { status ->
                    val level = status?.batteryPercent ?: return@collect
                    if (batterySaver.on.value) return@collect
                    lastThreshold = settings.laptopAlertThreshold.first()
                    if (!settings.laptopAlertEnabled.first()) return@collect
                    if (tracker.shouldWarn(status.deviceId, level, status.charging == true)) {
                        notifier.lowBattery(status.name, level)
                    }
                }
            }
        }

        private companion object {
            const val DEFAULT_THRESHOLD = 15
        }
    }
