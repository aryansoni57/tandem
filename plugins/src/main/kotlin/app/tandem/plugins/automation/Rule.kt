// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import app.tandem.core.data.RuleEntity
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getLong
import app.tandem.protocol.getString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Something that happens on the phone or to a link, and may start a rule. */
sealed interface Trigger {
    /** A paired laptop connected. A null [deviceId] means any. */
    data class DeviceConnected(val deviceId: String? = null) : Trigger

    /** A paired laptop disconnected. Only phone-side actions can still work: the link is gone. */
    data class DeviceDisconnected(val deviceId: String? = null) : Trigger

    data class WifiEntered(val ssid: String) : Trigger

    data class WifiLeft(val ssid: String) : Trigger

    data class Charging(val on: Boolean) : Trigger

    /** The phone battery fell below [percent]. */
    data class BatteryBelow(val percent: Int) : Trigger

    /** The screen turned off. */
    data object PhoneLocked : Trigger

    /** The screen has been off for [minutes]. One of [RuleChoices.LOCKED_MINUTES]. */
    data class PhoneLockedFor(val minutes: Int) : Trigger

    /** A call is ringing. */
    data object CallStarted : Trigger

    /** A time of day, in minutes after midnight. */
    data class TimeAt(val minuteOfDay: Int) : Trigger
}

/** A check made when a trigger fires. All of a rule's conditions must hold. */
sealed interface Condition {
    /** A laptop is connected. A null [deviceId] means any. */
    data class DeviceConnected(val deviceId: String? = null) : Condition

    /** The time of day is inside the window. It may cross midnight. */
    data class TimeWindow(val startMinute: Int, val endMinute: Int) : Condition
}

/** A phone feature a rule can switch. */
enum class SyncFeature { NOTIFICATIONS, CALL_ALERTS, OTP_RELAY, TEXT_FROM_LAPTOP }

sealed interface Action {
    data object LockLaptop : Action

    data object PauseLaptopMedia : Action

    /** Sets the laptop's default output to [percent] of its maximum. Zero mutes. */
    data class SetLaptopVolume(val percent: Int) : Action

    /** Runs a command from the laptop's list. A command that could shut down or log out is refused. */
    data class RunCommand(val key: String, val name: String, val command: String) : Action

    data class Ping(val message: String? = null) : Action

    data class RunMacro(val macroId: Long) : Action

    data class SetSync(val feature: SyncFeature, val on: Boolean) : Action
}

data class Rule(
    val id: Long,
    val enabled: Boolean,
    val name: String,
    val trigger: Trigger,
    val conditions: List<Condition> = emptyList(),
    val actions: List<Action> = emptyList(),
    val lastFiredAt: Long? = null,
)

/** The choices the editor offers, kept here so the engine and the editor agree. */
object RuleChoices {
    val LOCKED_MINUTES = listOf(1, 2, 5, 10, 15, 30)
}

/** Reads and writes rules as the JSON columns of [RuleEntity]. Damaged parts are dropped, never thrown. */
object RuleCodec {
    fun toEntity(rule: Rule): RuleEntity =
        RuleEntity(
            id = rule.id,
            enabled = rule.enabled,
            name = rule.name,
            triggerJson = encodeTrigger(rule.trigger).toString(),
            conditionsJson = JsonArray(rule.conditions.map(::encodeCondition)).toString(),
            actionsJson = JsonArray(rule.actions.map(::encodeAction)).toString(),
            lastFiredAt = rule.lastFiredAt,
        )

    /** Null when the trigger cannot be read: such a rule cannot run. */
    fun fromEntity(row: RuleEntity): Rule? {
        val trigger = (parse(row.triggerJson) as? JsonObject)?.let(::decodeTrigger) ?: return null
        return Rule(
            id = row.id,
            enabled = row.enabled,
            name = row.name,
            trigger = trigger,
            conditions = objects(row.conditionsJson).mapNotNull(::decodeCondition),
            actions = objects(row.actionsJson).mapNotNull(::decodeAction),
            lastFiredAt = row.lastFiredAt,
        )
    }

    private fun parse(text: String) =
        try {
            Json.parseToJsonElement(text)
        } catch (_: SerializationException) {
            null
        }

    private fun objects(text: String): List<JsonObject> =
        (
            parse(
                text,
            ) as? JsonArray
        ).orEmpty().filterIsInstance<JsonObject>()

    private fun encodeTrigger(trigger: Trigger): JsonObject =
        buildJsonObject {
            when (trigger) {
                is Trigger.DeviceConnected -> {
                    put("type", "connected")
                    trigger.deviceId?.let { put("device", it) }
                }
                is Trigger.DeviceDisconnected -> {
                    put("type", "disconnected")
                    trigger.deviceId?.let { put("device", it) }
                }
                is Trigger.WifiEntered -> {
                    put("type", "wifi_enter")
                    put("ssid", trigger.ssid)
                }
                is Trigger.WifiLeft -> {
                    put("type", "wifi_leave")
                    put("ssid", trigger.ssid)
                }
                is Trigger.Charging -> {
                    put("type", "charging")
                    put("on", trigger.on)
                }
                is Trigger.BatteryBelow -> {
                    put("type", "battery_below")
                    put("percent", trigger.percent)
                }
                Trigger.PhoneLocked -> put("type", "locked")
                is Trigger.PhoneLockedFor -> {
                    put("type", "locked_for")
                    put("minutes", trigger.minutes)
                }
                Trigger.CallStarted -> put("type", "call")
                is Trigger.TimeAt -> {
                    put("type", "time")
                    put("minute", trigger.minuteOfDay)
                }
            }
        }

    private fun decodeTrigger(obj: JsonObject): Trigger? =
        when (obj.getString("type")) {
            "connected" -> Trigger.DeviceConnected(obj.getString("device"))
            "disconnected" -> Trigger.DeviceDisconnected(obj.getString("device"))
            "wifi_enter" -> obj.getString("ssid")?.let(Trigger::WifiEntered)
            "wifi_leave" -> obj.getString("ssid")?.let(Trigger::WifiLeft)
            "charging" -> obj.getBoolean("on")?.let(Trigger::Charging)
            "battery_below" -> obj.getInt("percent")?.takeIf { it in 1..99 }?.let(Trigger::BatteryBelow)
            "locked" -> Trigger.PhoneLocked
            "locked_for" ->
                obj.getInt("minutes")?.takeIf { it in RuleChoices.LOCKED_MINUTES }?.let(Trigger::PhoneLockedFor)
            "call" -> Trigger.CallStarted
            "time" -> obj.getInt("minute")?.takeIf { it in 0 until MINUTES_PER_DAY }?.let(Trigger::TimeAt)
            else -> null
        }

    private fun encodeCondition(condition: Condition): JsonObject =
        buildJsonObject {
            when (condition) {
                is Condition.DeviceConnected -> {
                    put("type", "connected")
                    condition.deviceId?.let { put("device", it) }
                }
                is Condition.TimeWindow -> {
                    put("type", "window")
                    put("start", condition.startMinute)
                    put("end", condition.endMinute)
                }
            }
        }

    private fun decodeCondition(obj: JsonObject): Condition? =
        when (obj.getString("type")) {
            "connected" -> Condition.DeviceConnected(obj.getString("device"))
            "window" -> {
                val start = obj.getInt("start")
                val end = obj.getInt("end")
                if (start == null || end == null) null else Condition.TimeWindow(start, end)
            }
            else -> null
        }

    private fun encodeAction(action: Action): JsonObject =
        buildJsonObject {
            when (action) {
                Action.LockLaptop -> put("type", "lock")
                Action.PauseLaptopMedia -> put("type", "pause")
                is Action.SetLaptopVolume -> {
                    put("type", "volume")
                    put("percent", action.percent)
                }
                is Action.RunCommand -> {
                    put("type", "command")
                    put("key", action.key)
                    put("name", action.name)
                    put("command", action.command)
                }
                is Action.Ping -> {
                    put("type", "ping")
                    action.message?.let { put("message", it) }
                }
                is Action.RunMacro -> {
                    put("type", "macro")
                    put("id", action.macroId)
                }
                is Action.SetSync -> {
                    put("type", "sync")
                    put("feature", action.feature.name)
                    put("on", action.on)
                }
            }
        }

    private fun decodeAction(obj: JsonObject): Action? =
        when (obj.getString("type")) {
            "lock" -> Action.LockLaptop
            "pause" -> Action.PauseLaptopMedia
            "volume" -> obj.getInt("percent")?.let { Action.SetLaptopVolume(it.coerceIn(0, 100)) }
            "command" ->
                obj.getString("key")?.let {
                    Action.RunCommand(it, obj.getString("name") ?: it, obj.getString("command").orEmpty())
                }
            "ping" -> Action.Ping(obj.getString("message"))
            "macro" -> obj.getLong("id")?.let(Action::RunMacro)
            "sync" -> {
                val feature =
                    obj.getString("feature")?.let {
                            name ->
                        SyncFeature.entries.firstOrNull { it.name == name }
                    }
                val on = obj.getBoolean("on")
                if (feature == null || on == null) null else Action.SetSync(feature, on)
            }
            else -> null
        }

    const val MINUTES_PER_DAY = 24 * 60
}
