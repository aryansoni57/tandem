// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

/** Plain-language lines for rules, and the templates the editor starts from. */
object RuleText {
    fun describe(trigger: Trigger): String =
        when (trigger) {
            is Trigger.DeviceConnected -> "A laptop connects"
            is Trigger.DeviceDisconnected -> "A laptop disconnects"
            is Trigger.WifiEntered -> "Phone joins Wi-Fi ${trigger.ssid}"
            is Trigger.WifiLeft -> "Phone leaves Wi-Fi ${trigger.ssid}"
            is Trigger.Charging -> if (trigger.on) "Phone starts charging" else "Phone stops charging"
            is Trigger.BatteryBelow -> "Phone battery falls below ${trigger.percent}%"
            Trigger.PhoneLocked -> "Phone screen turns off"
            is Trigger.PhoneLockedFor -> "Phone screen stays off for ${trigger.minutes} min"
            Trigger.CallStarted -> "A call comes in"
            is Trigger.TimeAt -> "At ${time(trigger.minuteOfDay)}"
        }

    fun describe(condition: Condition): String =
        when (condition) {
            is Condition.DeviceConnected -> "a laptop is connected"
            is Condition.TimeWindow -> "between ${time(condition.startMinute)} and ${time(condition.endMinute)}"
        }

    fun describe(action: Action): String =
        when (action) {
            Action.LockLaptop -> "Lock the laptop"
            Action.PauseLaptopMedia -> "Pause the laptop's media"
            is Action.SetLaptopVolume ->
                if (action.percent == 0) "Mute the laptop" else "Set laptop volume to ${action.percent}%"
            is Action.RunCommand -> "Run ${action.name} on the laptop"
            is Action.Ping -> "Ping the laptop"
            is Action.RunMacro -> "Run a macro"
            is Action.SetSync -> "${if (action.on) "Turn on" else "Turn off"} ${feature(action.feature)}"
        }

    /** True when the trigger fires after the link is gone, so laptop actions cannot work. */
    fun linkAlreadyGone(trigger: Trigger): Boolean = trigger is Trigger.DeviceDisconnected

    /** True when the trigger needs the location permission to read the Wi-Fi name. */
    fun needsLocation(trigger: Trigger): Boolean = trigger is Trigger.WifiEntered || trigger is Trigger.WifiLeft

    fun time(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)

    private fun feature(feature: SyncFeature): String =
        when (feature) {
            SyncFeature.NOTIFICATIONS -> "notifications on the laptop"
            SyncFeature.CALL_ALERTS -> "call alerts"
            SyncFeature.OTP_RELAY -> "one-time code relay"
            SyncFeature.TEXT_FROM_LAPTOP -> "texting from the laptop"
        }
}

/** Ready-made rules. A template with a blank Wi-Fi name needs the user to fill it in before it can be saved. */
object RuleTemplates {
    val all: List<Rule> =
        listOf(
            Rule(0, true, "Pause laptop music on call", Trigger.CallStarted, actions = listOf(Action.PauseLaptopMedia)),
            Rule(
                0,
                true,
                "Lock laptop when I leave",
                Trigger.WifiLeft(""),
                actions = listOf(Action.LockLaptop),
            ),
            Rule(
                0,
                true,
                "Lock laptop when phone is locked for 5 min",
                Trigger.PhoneLockedFor(5),
                conditions = listOf(Condition.DeviceConnected(null)),
                actions = listOf(Action.LockLaptop),
            ),
            Rule(0, true, "Mute laptop at night", Trigger.TimeAt(22 * 60), actions = listOf(Action.SetLaptopVolume(0))),
        )

    /** Whether [rule] is ready to save. */
    fun isComplete(rule: Rule): Boolean {
        val trigger = rule.trigger
        val named = (trigger as? Trigger.WifiEntered)?.ssid ?: (trigger as? Trigger.WifiLeft)?.ssid
        return rule.name.isNotBlank() && rule.actions.isNotEmpty() && (named == null || named.isNotBlank())
    }
}
