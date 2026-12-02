// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import app.tandem.core.data.RuleEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleCodecTest {
    private val everything =
        Rule(
            id = 4,
            enabled = true,
            name = "All",
            trigger = Trigger.WifiLeft("Home"),
            conditions = listOf(Condition.DeviceConnected("a"), Condition.TimeWindow(22 * 60, 7 * 60)),
            actions =
                listOf(
                    Action.LockLaptop,
                    Action.PauseLaptopMedia,
                    Action.SetLaptopVolume(0),
                    Action.RunCommand("k", "Backup", "~/b.sh"),
                    Action.Ping("hi"),
                    Action.RunMacro(9),
                    Action.SetSync(SyncFeature.OTP_RELAY, false),
                ),
            lastFiredAt = 77,
        )

    @Test
    fun aRuleSurvivesARoundTripThroughTheDatabaseRow() {
        assertEquals(everything, RuleCodec.fromEntity(RuleCodec.toEntity(everything)))
    }

    @Test
    fun everyTriggerSurvivesARoundTrip() {
        val triggers =
            listOf(
                Trigger.DeviceConnected(null),
                Trigger.DeviceConnected("a"),
                Trigger.DeviceDisconnected("a"),
                Trigger.WifiEntered("Home"),
                Trigger.Charging(true),
                Trigger.BatteryBelow(20),
                Trigger.PhoneLocked,
                Trigger.PhoneLockedFor(5),
                Trigger.CallStarted,
                Trigger.TimeAt(22 * 60),
            )
        triggers.forEach {
            val rule = Rule(1, true, "t", it)
            assertEquals(rule, RuleCodec.fromEntity(RuleCodec.toEntity(rule)))
        }
    }

    @Test
    fun aDamagedTriggerMakesTheRuleUnreadable() {
        val row = RuleCodec.toEntity(everything).copy(triggerJson = """{"type":"nope"}""")
        assertNull(RuleCodec.fromEntity(row))
        assertNull(RuleCodec.fromEntity(row.copy(triggerJson = "not json")))
        assertNull(RuleCodec.fromEntity(row.copy(triggerJson = """{"type":"locked_for","minutes":7}""")))
        assertNull(RuleCodec.fromEntity(row.copy(triggerJson = """{"type":"time","minute":5000}""")))
    }

    @Test
    fun damagedConditionsAndActionsAreDropped() {
        val row =
            RuleEntity(
                1,
                true,
                "r",
                """{"type":"locked"}""",
                """[{"type":"x"},{"type":"connected"}]""",
                """[{"type":"lock"},{"type":"sync","feature":"BOGUS","on":true},"junk"]""",
                null,
            )
        val rule = RuleCodec.fromEntity(row)!!
        assertEquals(listOf<Condition>(Condition.DeviceConnected(null)), rule.conditions)
        assertEquals(listOf<Action>(Action.LockLaptop), rule.actions)
    }

    @Test
    fun aVolumeIsKeptInRange() {
        val row =
            RuleCodec.toEntity(
                Rule(1, true, "r", Trigger.PhoneLocked),
            ).copy(actionsJson = """[{"type":"volume","percent":900}]""")
        assertEquals(listOf<Action>(Action.SetLaptopVolume(100)), RuleCodec.fromEntity(row)!!.actions)
    }
}

class RuleMatcherTest {
    private fun matches(
        trigger: Trigger,
        event: TriggerEvent,
    ) = RuleMatcher.matches(trigger, event)

    @Test
    fun deviceTriggersMatchAnyDeviceOrTheNamedOne() {
        assertTrue(matches(Trigger.DeviceConnected(), TriggerEvent.DeviceConnected("a")))
        assertTrue(matches(Trigger.DeviceConnected("a"), TriggerEvent.DeviceConnected("a")))
        assertFalse(matches(Trigger.DeviceConnected("b"), TriggerEvent.DeviceConnected("a")))
        assertFalse(matches(Trigger.DeviceConnected(), TriggerEvent.DeviceDisconnected("a")))
    }

    @Test
    fun wifiMatchesTheNetworkName() {
        assertTrue(matches(Trigger.WifiLeft("Home"), TriggerEvent.WifiLeft("Home")))
        assertFalse(matches(Trigger.WifiLeft("Home"), TriggerEvent.WifiLeft("Work")))
        assertFalse(matches(Trigger.WifiEntered("Home"), TriggerEvent.WifiLeft("Home")))
    }

    @Test
    fun batteryBelowFiresOnlyWhenTheLevelCrossesTheLine() {
        val trigger = Trigger.BatteryBelow(20)
        assertTrue(matches(trigger, TriggerEvent.BatteryChanged(20, 19)))
        assertFalse(matches(trigger, TriggerEvent.BatteryChanged(19, 18)))
        assertFalse(matches(trigger, TriggerEvent.BatteryChanged(30, 25)))
        assertFalse(matches(trigger, TriggerEvent.BatteryChanged(15, 25)))
    }

    @Test
    fun screenAndTimeAndCallTriggers() {
        assertTrue(matches(Trigger.PhoneLocked, TriggerEvent.ScreenOff))
        assertTrue(matches(Trigger.PhoneLockedFor(5), TriggerEvent.ScreenOffFor(5)))
        assertFalse(matches(Trigger.PhoneLockedFor(5), TriggerEvent.ScreenOffFor(10)))
        assertTrue(matches(Trigger.TimeAt(60), TriggerEvent.TimeReached(60)))
        assertFalse(matches(Trigger.TimeAt(60), TriggerEvent.TimeReached(61)))
        assertTrue(matches(Trigger.CallStarted, TriggerEvent.CallRinging))
        assertTrue(matches(Trigger.Charging(true), TriggerEvent.ChargingChanged(true)))
        assertFalse(matches(Trigger.Charging(true), TriggerEvent.ChargingChanged(false)))
    }
}

class RuleEngineTest {
    private class Source(var rules: List<Rule>) : RuleSource {
        val fired = mutableListOf<Long>()

        override suspend fun enabled() = rules.filter { it.enabled }

        override suspend fun markFired(
            id: Long,
            at: Long,
        ) {
            fired += id
        }
    }

    private class State(var connected: Boolean = true, var minute: Int = 12 * 60) : ConditionState {
        override fun isConnected(deviceId: String?) = connected

        override fun minuteOfDay() = minute
    }

    private val ran = mutableListOf<Action>()
    private var clock = 1_000L
    private var failOn: Action? = null

    private fun engine(
        source: Source,
        state: State = State(),
    ) = RuleEngine(source, state, { action, _ ->
        ran += action
        action != failOn
    }, now = { clock }, minGapMs = 5_000)

    private fun rule(
        id: Long,
        trigger: Trigger = Trigger.PhoneLocked,
        conditions: List<Condition> = emptyList(),
        actions: List<Action> = listOf(Action.LockLaptop),
        enabled: Boolean = true,
    ) = Rule(id, enabled, "r$id", trigger, conditions, actions)

    @Test
    fun aMatchingRuleRunsItsActionsInOrder() =
        runBlocking {
            val source = Source(listOf(rule(1, actions = listOf(Action.PauseLaptopMedia, Action.LockLaptop))))
            assertEquals(listOf(1L), engine(source).handle(TriggerEvent.ScreenOff))
            assertEquals(listOf(Action.PauseLaptopMedia, Action.LockLaptop), ran)
            assertEquals(listOf(1L), source.fired)
        }

    @Test
    fun otherEventsAndDisabledRulesDoNothing() =
        runBlocking {
            val source = Source(listOf(rule(1), rule(2, enabled = false)))
            val engine = engine(source)
            assertTrue(engine.handle(TriggerEvent.CallRinging).isEmpty())
            assertEquals(listOf(1L), engine.handle(TriggerEvent.ScreenOff))
        }

    @Test
    fun aFailingActionDoesNotStopTheOthers() =
        runBlocking {
            failOn = Action.PauseLaptopMedia
            val source = Source(listOf(rule(1, actions = listOf(Action.PauseLaptopMedia, Action.LockLaptop))))
            engine(source).handle(TriggerEvent.ScreenOff)
            assertEquals(2, ran.size)
        }

    @Test
    fun conditionsMustAllHold() =
        runBlocking {
            val night = Condition.TimeWindow(22 * 60, 7 * 60)
            val source = Source(listOf(rule(1, conditions = listOf(Condition.DeviceConnected(null), night))))
            val state = State(connected = true, minute = 12 * 60)
            val engine = engine(source, state)
            assertTrue(engine.handle(TriggerEvent.ScreenOff).isEmpty())
            state.minute = 23 * 60
            state.connected = false
            assertTrue(engine.handle(TriggerEvent.ScreenOff).isEmpty())
            state.connected = true
            assertEquals(listOf(1L), engine.handle(TriggerEvent.ScreenOff))
        }

    @Test
    fun theLoopGuardSkipsARuleThatFiredJustBefore() =
        runBlocking {
            val engine = engine(Source(listOf(rule(1))))
            assertEquals(listOf(1L), engine.handle(TriggerEvent.ScreenOff))
            clock += 1_000
            assertTrue(engine.handle(TriggerEvent.ScreenOff).isEmpty())
            clock += 5_000
            assertEquals(listOf(1L), engine.handle(TriggerEvent.ScreenOff))
            assertEquals(2, ran.size)
        }

    @Test
    fun theGuardIsPerRule() =
        runBlocking {
            val engine = engine(Source(listOf(rule(1), rule(2))))
            assertEquals(listOf(1L, 2L), engine.handle(TriggerEvent.ScreenOff))
        }

    @Test
    fun aRuleFailedByConditionsDoesNotUseUpItsGap() =
        runBlocking {
            val state = State(connected = false)
            val engine = engine(Source(listOf(rule(1, conditions = listOf(Condition.DeviceConnected(null))))), state)
            assertTrue(engine.handle(TriggerEvent.ScreenOff).isEmpty())
            state.connected = true
            assertEquals(listOf(1L), engine.handle(TriggerEvent.ScreenOff))
        }
}

class RuleTextTest {
    @Test
    fun linesAreReadable() {
        assertEquals("Phone leaves Wi-Fi Home", RuleText.describe(Trigger.WifiLeft("Home")))
        assertEquals("At 07:05", RuleText.describe(Trigger.TimeAt(7 * 60 + 5)))
        assertEquals("Mute the laptop", RuleText.describe(Action.SetLaptopVolume(0)))
        assertEquals("between 22:00 and 07:00", RuleText.describe(Condition.TimeWindow(22 * 60, 7 * 60)))
    }

    @Test
    fun onlyDisconnectLosesTheLink() {
        assertTrue(RuleText.linkAlreadyGone(Trigger.DeviceDisconnected()))
        assertFalse(RuleText.linkAlreadyGone(Trigger.WifiLeft("Home")))
        assertTrue(RuleText.needsLocation(Trigger.WifiEntered("Home")))
        assertFalse(RuleText.needsLocation(Trigger.CallStarted))
    }

    @Test
    fun templatesNeedTheirBlanksFilledBeforeSaving() {
        assertTrue(RuleTemplates.all.isNotEmpty())
        val leave = RuleTemplates.all.first { it.trigger is Trigger.WifiLeft }
        assertFalse(RuleTemplates.isComplete(leave))
        assertTrue(RuleTemplates.isComplete(leave.copy(trigger = Trigger.WifiLeft("Home"))))
        assertFalse(RuleTemplates.isComplete(leave.copy(trigger = Trigger.WifiLeft("Home"), actions = emptyList())))
        RuleTemplates.all.filter { it.trigger !is Trigger.WifiLeft }.forEach {
            assertTrue(
                RuleTemplates.isComplete(it),
            )
        }
    }
}
