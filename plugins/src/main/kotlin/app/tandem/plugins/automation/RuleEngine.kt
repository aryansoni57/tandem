// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import app.tandem.plugins.notifications.QuietHours
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** What happened. The sources turn broadcasts and link changes into these. */
sealed interface TriggerEvent {
    data class DeviceConnected(val deviceId: String) : TriggerEvent

    data class DeviceDisconnected(val deviceId: String) : TriggerEvent

    data class WifiEntered(val ssid: String) : TriggerEvent

    data class WifiLeft(val ssid: String) : TriggerEvent

    data class ChargingChanged(val on: Boolean) : TriggerEvent

    /** The battery level moved from [from] to [to] percent. */
    data class BatteryChanged(val from: Int, val to: Int) : TriggerEvent

    data object ScreenOff : TriggerEvent

    /** The screen has been off for [minutes], a checkpoint of [RuleChoices.LOCKED_MINUTES]. */
    data class ScreenOffFor(val minutes: Int) : TriggerEvent

    data object CallRinging : TriggerEvent

    data class TimeReached(val minuteOfDay: Int) : TriggerEvent
}

/** Whether an event is the trigger of a rule. */
object RuleMatcher {
    fun matches(
        trigger: Trigger,
        event: TriggerEvent,
    ): Boolean =
        when (trigger) {
            is Trigger.DeviceConnected ->
                event is TriggerEvent.DeviceConnected &&
                    (trigger.deviceId == null || trigger.deviceId == event.deviceId)
            is Trigger.DeviceDisconnected ->
                event is TriggerEvent.DeviceDisconnected &&
                    (trigger.deviceId == null || trigger.deviceId == event.deviceId)
            is Trigger.WifiEntered -> event is TriggerEvent.WifiEntered && event.ssid == trigger.ssid
            is Trigger.WifiLeft -> event is TriggerEvent.WifiLeft && event.ssid == trigger.ssid
            is Trigger.Charging -> event is TriggerEvent.ChargingChanged && event.on == trigger.on
            // Fires once, when the level crosses the line, not at every reading below it.
            is Trigger.BatteryBelow ->
                event is TriggerEvent.BatteryChanged && event.from >= trigger.percent && event.to < trigger.percent
            Trigger.PhoneLocked -> event is TriggerEvent.ScreenOff
            is Trigger.PhoneLockedFor -> event is TriggerEvent.ScreenOffFor && event.minutes == trigger.minutes
            Trigger.CallStarted -> event is TriggerEvent.CallRinging
            is Trigger.TimeAt -> event is TriggerEvent.TimeReached && event.minuteOfDay == trigger.minuteOfDay
        }
}

/** The phone state that conditions look at. */
interface ConditionState {
    fun isConnected(deviceId: String?): Boolean

    fun minuteOfDay(): Int
}

/** Does one thing a rule asks for. Returns false when it could not be done. */
fun interface ActionRunner {
    suspend fun run(
        action: Action,
        event: TriggerEvent,
    ): Boolean
}

/** Where the engine reads rules and records that one fired. */
interface RuleSource {
    suspend fun enabled(): List<Rule>

    suspend fun markFired(
        id: Long,
        at: Long,
    )
}

/**
 * Runs rules when events arrive. A rule fires at most once per [minGapMs], so two events that come
 * close together, or a rule whose action causes its own trigger, cannot loop. A rule's actions run in
 * order, and one that fails does not stop the others.
 */
class RuleEngine(
    private val rules: RuleSource,
    private val state: ConditionState,
    private val actions: ActionRunner,
    private val now: () -> Long = System::currentTimeMillis,
    private val minGapMs: Long = DEFAULT_GAP_MS,
) {
    private val lastFired = HashMap<Long, Long>()

    /** Handles every event of [events] in [scope]. */
    fun start(
        scope: CoroutineScope,
        events: Flow<TriggerEvent>,
    ) {
        scope.launch { events.collect { handle(it) } }
    }

    /** Runs the rules that [event] triggers. Returns the ids of the rules that fired. */
    suspend fun handle(event: TriggerEvent): List<Long> {
        val fired = mutableListOf<Long>()
        for (rule in rules.enabled()) {
            if (!RuleMatcher.matches(rule.trigger, event)) continue
            if (!conditionsHold(rule.conditions)) continue
            if (!claim(rule.id)) continue
            fired += rule.id
            rules.markFired(rule.id, now())
            for (action in rule.actions) runCatching { actions.run(action, event) }
        }
        return fired
    }

    private fun conditionsHold(conditions: List<Condition>): Boolean =
        conditions.all { condition ->
            when (condition) {
                is Condition.DeviceConnected -> state.isConnected(condition.deviceId)
                is Condition.TimeWindow ->
                    QuietHours.contains(state.minuteOfDay(), condition.startMinute, condition.endMinute)
            }
        }

    @Synchronized
    private fun claim(id: Long): Boolean {
        val at = now()
        val previous = lastFired[id]
        if (previous != null && at - previous < minGapMs) return false
        lastFired[id] = at
        return true
    }

    companion object {
        const val DEFAULT_GAP_MS = 5_000L
    }
}
