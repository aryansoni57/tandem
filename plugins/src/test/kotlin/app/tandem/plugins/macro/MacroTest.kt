// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.macro

import app.tandem.plugins.FakePeerSender
import app.tandem.plugins.mousepad.MousepadSender
import app.tandem.protocol.body.KeyModifiers
import app.tandem.protocol.body.MprisAction
import app.tandem.protocol.body.SpecialKey
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MacroCodecTest {
    @Test
    fun everyStepKindSurvivesARoundTrip() {
        val steps =
            listOf(
                MacroStep.Keys(key = "t", modifiers = KeyModifiers(ctrl = true, shift = true)),
                MacroStep.Keys(special = SpecialKey.PrintScreen),
                MacroStep.Text("hello\nworld"),
                MacroStep.Command("k1", "Backup", "~/backup.sh"),
                MacroStep.Media(MprisAction.PlayPause),
                MacroStep.Delay(250),
            )
        assertEquals(steps, MacroCodec.decode(MacroCodec.encode(steps)))
    }

    @Test
    fun damagedStepsAreSkippedInsteadOfFailing() {
        val text =
            """[{"type":"keys"},{"type":"keys","key":"a","special":"Tab"},{"type":"bogus"},
                {"type":"text","text":""},{"type":"delay","ms":99999999},{"type":"keys","key":"x"}]"""
        assertEquals(
            listOf(MacroStep.Delay(MacroCodec.MAX_DELAY_MS), MacroStep.Keys(key = "x")),
            MacroCodec.decode(text),
        )
        assertTrue(MacroCodec.decode("not json").isEmpty())
        assertTrue(MacroCodec.decode("{}").isEmpty())
    }

    @Test
    fun presetsAreValidAndHaveLabels() {
        assertTrue(MacroPresets.all.isNotEmpty())
        MacroPresets.all.forEach { preset ->
            assertTrue(preset.label.isNotBlank())
            assertEquals(preset.steps, MacroCodec.decode(MacroCodec.encode(preset.steps)))
        }
    }
}

private class Recording(private val refuseAt: Int = -1) : MacroActions {
    val calls = mutableListOf<String>()

    private fun record(what: String): Boolean {
        calls += what
        return calls.size - 1 != refuseAt
    }

    override suspend fun keys(step: MacroStep.Keys) = record("keys:${step.key ?: step.special}")

    override suspend fun text(text: String) = record("text:$text")

    override suspend fun command(key: String) = record("command:$key")

    override suspend fun media(action: MprisAction) = record("media:${action.name}")
}

class MacroRunnerTest {
    private val steps =
        listOf(
            MacroStep.Keys(key = "a"),
            MacroStep.Text("b"),
            MacroStep.Command("k", "n", "c"),
            MacroStep.Media(MprisAction.Pause),
        )

    private fun runner(actions: MacroActions) =
        MacroRunner(actions, CoroutineScope(Job() + Dispatchers.Default), gapMs = 0)

    @Test
    fun stepsRunInOrder() =
        runBlocking {
            val actions = Recording()
            assertEquals(MacroResult.Done, runner(actions).run(steps))
            assertEquals(listOf("keys:a", "text:b", "command:k", "media:Pause"), actions.calls)
        }

    @Test
    fun aRefusedStepStopsTheRest() =
        runBlocking {
            val actions = Recording(refuseAt = 1)
            assertEquals(MacroResult.Failed(1), runner(actions).run(steps))
            assertEquals(2, actions.calls.size)
        }

    @Test
    fun aDelayWaitsBeforeTheNextStep() =
        runBlocking {
            val actions = Recording()
            val started = System.nanoTime()
            runner(actions).run(listOf(MacroStep.Delay(80), MacroStep.Text("x")))
            assertTrue((System.nanoTime() - started) / 1_000_000 >= 70)
            assertEquals(listOf("text:x"), actions.calls)
        }

    @Test
    fun cancelStopsAMacroBetweenSteps() =
        runBlocking {
            val actions = Recording()
            val runner = runner(actions)
            val result = CompletableDeferred<MacroResult>()
            runner.launch(7, listOf(MacroStep.Text("first"), MacroStep.Delay(5_000), MacroStep.Text("never"))) {
                result.complete(it)
            }
            while (actions.calls.isEmpty()) kotlinx.coroutines.delay(5)
            assertEquals(7L, runner.activeId.value)
            runner.cancel()
            assertEquals(MacroResult.Cancelled, withTimeout(2_000) { result.await() })
            assertNull(runner.activeId.value)
            assertEquals(listOf("text:first"), actions.calls)
        }

    @Test
    fun startingAMacroCancelsTheOneThatRuns() =
        runBlocking {
            val actions = Recording()
            val runner = runner(actions)
            val first = CompletableDeferred<MacroResult>()
            val second = CompletableDeferred<MacroResult>()
            runner.launch(1, listOf(MacroStep.Delay(5_000), MacroStep.Text("late"))) { first.complete(it) }
            runner.launch(2, listOf(MacroStep.Text("now"))) { second.complete(it) }
            assertEquals(MacroResult.Cancelled, withTimeout(2_000) { first.await() })
            assertEquals(MacroResult.Done, withTimeout(2_000) { second.await() })
            assertEquals(listOf("text:now"), actions.calls)
        }
}

class LiveMacroActionsTest {
    private val peers = FakePeerSender()
    private val sender = MousepadSender(peers, { "dev" }, CoroutineScope(Job()))

    private fun actions() =
        LiveMacroActions(
            sender,
            app.tandem.plugins.runcommand.RunCommandController(peers, app.tandem.plugins.runcommand.RunCommandState()),
            app.tandem.plugins.mpris.MprisController(peers, app.tandem.plugins.mpris.MprisState()),
        )

    @Test
    fun aKeyComboSendsTheCharacterWithItsModifiers() =
        runBlocking {
            assertTrue(actions().keys(MacroStep.Keys(key = "t", modifiers = KeyModifiers(ctrl = true, shift = true))))
            val body = peers.sent.single().second.body
            assertEquals("t", body.getString("key"))
            assertEquals(true, body.getBoolean("ctrl"))
            assertEquals(true, body.getBoolean("shift"))
            assertNull(body.getBoolean("alt"))
        }

    @Test
    fun aSpecialKeySendsItsDesktopCode() =
        runBlocking {
            actions().keys(MacroStep.Keys(special = SpecialKey.PrintScreen))
            assertEquals(15, peers.sent.single().second.body.getInt("specialKey"))
        }

    @Test
    fun superIsSentAsSuper() =
        runBlocking {
            actions().keys(MacroStep.Keys(key = "l", modifiers = KeyModifiers(superKey = true)))
            assertEquals(true, peers.sent.single().second.body.getBoolean("super"))
        }

    @Test
    fun aKeyStepWithNothingToPressIsRefused() =
        runBlocking {
            assertFalse(actions().keys(MacroStep.Keys()))
            assertTrue(peers.sent.isEmpty())
        }
}

class MacroQuickActionTest {
    private val unused = FakePeerSender()

    @Test
    fun anUnknownMacroOrArgumentDoesNotRun() =
        runBlocking {
            val action = quickAction(null)
            assertFalse(action.run(null))
            assertFalse(action.run("abc"))
            assertFalse(action.run("5"))
        }

    @Test
    fun aDestructiveCommandStepIsRefusedWithoutAConfirm() =
        runBlocking {
            val macro = Macro(5, "Off", "power", listOf(MacroStep.Command("k", "Shut down", "poweroff")))
            val recorded = Recording()
            val action = quickAction(macro, recorded, destructive = true)
            assertFalse(action.run("5"))
            assertTrue(recorded.calls.isEmpty())
        }

    @Test
    fun aSafeMacroRuns() =
        runBlocking {
            val macro = Macro(5, "Copy", "copy", listOf(MacroStep.Keys(key = "c")))
            val recorded = Recording()
            assertTrue(quickAction(macro, recorded, destructive = false).run("5"))
            assertEquals(listOf("keys:c"), recorded.calls)
        }

    private fun quickAction(
        macro: Macro?,
        actions: MacroActions = Recording(),
        destructive: Boolean = false,
    ): MacroQuickAction {
        val store =
            object : MacroLookup {
                override suspend fun get(id: Long) = macro?.takeIf { it.id == id }
            }
        return MacroQuickAction(store, MacroRunner(actions, CoroutineScope(Job()), gapMs = 0)) { destructive }
    }
}
