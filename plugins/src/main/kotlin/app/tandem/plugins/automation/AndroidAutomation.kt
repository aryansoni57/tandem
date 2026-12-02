// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import app.tandem.core.data.SettingsStore
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.PeerSender
import app.tandem.plugins.lockdevice.LockDeviceController
import app.tandem.plugins.macro.MacroResult
import app.tandem.plugins.macro.MacroRunner
import app.tandem.plugins.macro.MacroSafety
import app.tandem.plugins.macro.MacroStep
import app.tandem.plugins.macro.MacroStore
import app.tandem.plugins.mpris.MprisController
import app.tandem.plugins.runcommand.RunCommandController
import app.tandem.plugins.systemvolume.SystemVolumeController
import app.tandem.plugins.systemvolume.SystemVolumeState
import app.tandem.protocol.body.MprisAction
import app.tandem.protocol.body.PingBody
import dagger.Lazy
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/** Where trigger events from every source meet. */
@Singleton
class TriggerBus
    @Inject
    constructor() {
        private val flow = MutableSharedFlow<TriggerEvent>(extraBufferCapacity = 64)
        val events: SharedFlow<TriggerEvent> = flow.asSharedFlow()

        fun emit(event: TriggerEvent) {
            flow.tryEmit(event)
        }
    }

/** What the phone is doing now, kept by the trigger sources for features that need to look at it. */
@Singleton
class PhoneState
    @Inject
    constructor() {
        private val wifi = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        private val power = kotlinx.coroutines.flow.MutableStateFlow(false)

        /** The Wi-Fi name, or null when not on Wi-Fi or when Android hides it. */
        val ssid: kotlinx.coroutines.flow.StateFlow<String?> = wifi

        val charging: kotlinx.coroutines.flow.StateFlow<Boolean> = power

        internal fun setSsid(value: String?) {
            wifi.value = value
        }

        internal fun setCharging(value: Boolean) {
            power.value = value
        }
    }

/** Laptops that are paired and connected now. */
@Singleton
class ConnectedLaptops
    @Inject
    constructor(
        // Lazy: DeviceManager builds the plugin registry, which holds descriptors of this module.
        private val devices: Lazy<DeviceManager>,
    ) : ConditionState {
        fun ids(): List<String> =
            devices.get().deviceStates.value.filter { it.paired && it.reachable }.map { it.deviceId }

        override fun isConnected(deviceId: String?): Boolean =
            ids().let {
                if (deviceId == null) it.isNotEmpty() else deviceId in it
            }

        override fun minuteOfDay(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

        fun connectedFlow() =
            devices.get().deviceStates.map { states ->
                states.filter {
                    it.paired && it.reachable
                }.map { it.deviceId }.toSet()
            }
    }

/** Runs rule actions on the connected laptops and on this phone. */
@Singleton
class LiveActionRunner
    @Inject
    constructor(
        private val laptops: ConnectedLaptops,
        private val lock: LockDeviceController,
        private val mpris: MprisController,
        private val volume: SystemVolumeController,
        private val volumeState: SystemVolumeState,
        private val commands: RunCommandController,
        private val macros: MacroStore,
        private val macroRunner: MacroRunner,
        private val safety: MacroSafety,
        private val settings: SettingsStore,
        private val peers: Lazy<PeerSender>,
    ) : ActionRunner {
        override suspend fun run(
            action: Action,
            event: TriggerEvent,
        ): Boolean =
            when (action) {
                Action.LockLaptop -> anySucceeds { lock.setLocked(it, true) }
                Action.PauseLaptopMedia -> mpris.action(MprisAction.Pause)
                is Action.SetLaptopVolume -> anySucceeds { setVolume(it, action.percent) }
                is Action.RunCommand ->
                    // Nobody is there to confirm, so a command that could shut down or log out is refused.
                    !safety.isDestructive(MacroStep.Command(action.key, action.name, action.command)) &&
                        commands.run(action.key)
                is Action.Ping -> anySucceeds { peers.get().sendPacket(it, PingBody(action.message).toPacket()) }
                is Action.RunMacro -> runMacro(action.macroId)
                is Action.SetSync -> setSync(action)
            }

        private suspend fun anySucceeds(block: suspend (String) -> Boolean): Boolean =
            laptops.ids().map { block(it) }.any { it }

        private suspend fun setVolume(
            deviceId: String,
            percent: Int,
        ): Boolean {
            val sinks = volumeState.bySink.value[deviceId].orEmpty()
            val sink = sinks.firstOrNull { it.enabled } ?: sinks.firstOrNull() ?: return false
            val level = (sink.maxVolume.toLong() * percent / PERCENT).toInt()
            val set = volume.setVolume(deviceId, sink.name, level)
            val wantMuted = percent == 0
            if (sink.muted != wantMuted) volume.setMuted(deviceId, sink.name, wantMuted)
            return set
        }

        private suspend fun runMacro(id: Long): Boolean {
            val macro = macros.get(id) ?: return false
            if (macro.steps.filterIsInstance<MacroStep.Command>().any(safety::isDestructive)) return false
            return macroRunner.run(macro.steps) == MacroResult.Done
        }

        private suspend fun setSync(action: Action.SetSync): Boolean {
            when (action.feature) {
                SyncFeature.NOTIFICATIONS -> settings.setNotifShowOnLaptop(action.on)
                SyncFeature.CALL_ALERTS -> settings.setCallAlerts(action.on)
                SyncFeature.OTP_RELAY -> settings.setOtpEnabled(action.on)
                SyncFeature.TEXT_FROM_LAPTOP -> settings.setSmsFromLaptop(action.on)
            }
            return true
        }

        private companion object {
            const val PERCENT = 100
        }
    }

/** The alarm for the next time-of-day trigger. Inexact: it needs no special permission and may run a little late. */
@AndroidEntryPoint
class TimeTriggerReceiver : BroadcastReceiver() {
    @Inject lateinit var bus: TriggerBus

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val minute = intent.getIntExtra(EXTRA_MINUTE, -1)
        if (minute >= 0) bus.emit(TriggerEvent.TimeReached(minute))
    }

    companion object {
        const val EXTRA_MINUTE = "app.tandem.extra.TRIGGER_MINUTE"
    }
}

/**
 * Listens for the things that start rules and turns them into [TriggerEvent]s on the [TriggerBus]. Every
 * source is event driven: broadcasts, a network callback and one alarm, never polling.
 */
@Singleton
class AndroidTriggerSources
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val bus: TriggerBus,
        private val laptops: ConnectedLaptops,
        private val rules: RuleStore,
        private val phone: PhoneState,
    ) {
        private var started = false

        @Synchronized
        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            connections(scope)
            battery()
            screen(scope)
            wifi()
            timeAlarm(scope)
        }

        private fun connections(scope: CoroutineScope) {
            val tracker = ConnectionTracker()
            scope.launch {
                laptops.connectedFlow().distinctUntilChanged().collect {
                    tracker.update(
                        it,
                    ).forEach(bus::emit)
                }
            }
        }

        private fun battery() {
            val tracker = BatteryTracker()
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) = readBattery(intent, tracker)
                }
            val sticky =
                ContextCompat.registerReceiver(
                    context,
                    receiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            if (sticky != null) readBattery(sticky, tracker)
        }

        private fun readBattery(
            intent: Intent,
            tracker: BatteryTracker,
        ) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level < 0 || scale <= 0) return
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging =
                status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            phone.setCharging(charging)
            tracker.update(level * 100 / scale, charging).forEach(bus::emit)
        }

        private fun screen(scope: CoroutineScope) {
            val timers = ScreenOffTimers(scope, bus::emit)
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        when (intent.action) {
                            Intent.ACTION_SCREEN_OFF -> timers.screenOff()
                            Intent.ACTION_USER_PRESENT, Intent.ACTION_SCREEN_ON -> timers.screenOn()
                        }
                    }
                }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        private fun wifi() {
            val tracker = SsidTracker()
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            val callback =
                object : ConnectivityManager.NetworkCallback(
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) FLAG_INCLUDE_LOCATION_INFO else 0,
                ) {
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) {
                        val ssid =
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                cleanSsid((capabilities.transportInfo as? WifiInfo)?.ssid)
                            } else {
                                legacySsid()
                            }
                        phone.setSsid(ssid)
                        tracker.update(ssid).forEach(bus::emit)
                    }

                    override fun onLost(network: Network) {
                        phone.setSsid(null)
                        tracker.update(null).forEach(bus::emit)
                    }
                }
            runCatching { manager.registerNetworkCallback(request, callback) }
        }

        /** Android 9 and older give the name through the Wi-Fi manager. */
        private fun legacySsid(): String? =
            runCatching {
                @Suppress("DEPRECATION")
                cleanSsid(context.getSystemService(WifiManager::class.java).connectionInfo?.ssid)
            }.getOrNull()

        private fun timeAlarm(scope: CoroutineScope) {
            val alarms = context.getSystemService(AlarmManager::class.java)
            scope.launch {
                rules.rules.map { list ->
                    list.filter { it.enabled }.mapNotNull { (it.trigger as? Trigger.TimeAt)?.minuteOfDay }.toSet()
                }.distinctUntilChanged().collect { minutes -> schedule(alarms, minutes) }
            }
            // After an alarm fires the next one is scheduled from the same list.
            scope.launch {
                bus.events.collect { event ->
                    if (event is TriggerEvent.TimeReached) {
                        val minutes =
                            rules.enabled().mapNotNull { (it.trigger as? Trigger.TimeAt)?.minuteOfDay }.toSet()
                        schedule(alarms, minutes)
                    }
                }
            }
        }

        private fun schedule(
            alarms: AlarmManager,
            minutes: Set<Int>,
        ) {
            val intentFor = { minute: Int ->
                PendingIntent.getBroadcast(
                    context,
                    ALARM_CODE,
                    Intent(context, TimeTriggerReceiver::class.java).putExtra(TimeTriggerReceiver.EXTRA_MINUTE, minute),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }
            val zone = ZoneId.systemDefault()
            val now = ZonedDateTime.now(zone)
            val dayStart = now.toLocalDate().atStartOfDay(zone)
            val next =
                NextTime.after(
                    nowMs = now.toInstant().toEpochMilli(),
                    dayStartMs = dayStart.toInstant().toEpochMilli(),
                    dayMs = dayStart.plusDays(1).toInstant().toEpochMilli() - dayStart.toInstant().toEpochMilli(),
                    minutes = minutes,
                )
            if (next == null) {
                alarms.cancel(intentFor(0))
                return
            }
            val (minute, delayMs) = next
            alarms.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMs,
                intentFor(minute),
            )
        }

        private companion object {
            const val ALARM_CODE = 4401
            const val FLAG_INCLUDE_LOCATION_INFO = 1
        }
    }

/** Strips the quotes the system puts around a network name, and drops the placeholder for an unreadable one. */
fun cleanSsid(raw: String?): String? {
    val trimmed = raw?.trim()?.removeSurrounding("\"") ?: return null
    return trimmed.takeIf { it.isNotEmpty() && it != "<unknown ssid>" && it != "0x" }
}

/** Starts the sources and the engine. Call once from the application. */
@Singleton
class Automation
    @Inject
    constructor(
        private val sources: AndroidTriggerSources,
        private val bus: TriggerBus,
        private val rules: RuleStore,
        private val laptops: ConnectedLaptops,
        private val actions: LiveActionRunner,
    ) {
        fun start(scope: CoroutineScope) {
            RuleEngine(rules, laptops, actions).start(scope, bus.events)
            sources.start(scope)
        }
    }
