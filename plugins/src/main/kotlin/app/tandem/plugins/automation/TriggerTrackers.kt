// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Turns the set of connected laptops into connect and disconnect events. The first reading is only a baseline. */
class ConnectionTracker {
    private var known: Set<String>? = null

    @Synchronized
    fun update(connected: Set<String>): List<TriggerEvent> {
        val before = known
        known = connected
        if (before == null) return emptyList()
        return (connected - before).sorted().map { TriggerEvent.DeviceConnected(it) } +
            (before - connected).sorted().map { TriggerEvent.DeviceDisconnected(it) }
    }
}

/** Turns battery readings into charging and level events. The first reading is only a baseline. */
class BatteryTracker {
    private var level: Int? = null
    private var charging: Boolean? = null

    @Synchronized
    fun update(
        newLevel: Int,
        newCharging: Boolean,
    ): List<TriggerEvent> {
        val events = mutableListOf<TriggerEvent>()
        val previousCharging = charging
        val previousLevel = level
        charging = newCharging
        level = newLevel
        if (previousCharging != null && previousCharging != newCharging) {
            events += TriggerEvent.ChargingChanged(newCharging)
        }
        if (previousLevel != null && previousLevel != newLevel) {
            events += TriggerEvent.BatteryChanged(previousLevel, newLevel)
        }
        return events
    }
}

/** Turns the current Wi-Fi name into enter and leave events. A null name means no known Wi-Fi. */
class SsidTracker {
    private var current: String? = null
    private var seeded = false

    @Synchronized
    fun update(ssid: String?): List<TriggerEvent> {
        val before = current
        val first = !seeded
        seeded = true
        current = ssid
        if (first || before == ssid) return emptyList()
        return listOfNotNull(
            before?.let { TriggerEvent.WifiLeft(it) },
            ssid?.let { TriggerEvent.WifiEntered(it) },
        )
    }
}

/**
 * Counts how long the screen has been off. After [screenOff], it emits [TriggerEvent.ScreenOffFor] at
 * each checkpoint of [RuleChoices.LOCKED_MINUTES] until [screenOn]. [unitMs] is one minute, and is
 * shorter in tests.
 */
class ScreenOffTimers(
    private val scope: CoroutineScope,
    private val emit: (TriggerEvent) -> Unit,
    private val unitMs: Long = 60_000L,
) {
    private var job: Job? = null

    @Synchronized
    fun screenOff() {
        job?.cancel()
        emit(TriggerEvent.ScreenOff)
        job =
            scope.launch {
                var waited = 0
                for (minutes in RuleChoices.LOCKED_MINUTES) {
                    delay((minutes - waited) * unitMs)
                    waited = minutes
                    emit(TriggerEvent.ScreenOffFor(minutes))
                }
            }
    }

    @Synchronized
    fun screenOn() {
        job?.cancel()
        job = null
    }
}

/** When the next time-of-day trigger is due. */
object NextTime {
    /**
     * The earliest of [minutes] (minutes after midnight) that comes after [nowMs]. Returns the minute of day
     * and the delay in milliseconds, or null when there are none. [dayStartMs] is midnight of today in the
     * phone's time zone, and [dayMs] is the length of today, which is not 24 hours on a clock change day.
     */
    fun after(
        nowMs: Long,
        dayStartMs: Long,
        dayMs: Long,
        minutes: Set<Int>,
    ): Pair<Int, Long>? {
        if (minutes.isEmpty()) return null
        val minuteMs = 60_000L
        val candidates =
            minutes.map { minute ->
                val today = dayStartMs + minute * minuteMs
                minute to if (today > nowMs) today - nowMs else today + dayMs - nowMs
            }
        return candidates.minByOrNull { it.second }
    }
}
