// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.deck

import app.tandem.plugins.macro.MacroStep
import app.tandem.protocol.body.KeyModifiers
import app.tandem.protocol.body.SpecialKey
import org.junit.Assert.assertEquals
import org.junit.Test

class MacroStepsTest {
    @Test
    fun keysShowTheirModifiers() {
        val step = MacroStep.Keys(key = "t", modifiers = KeyModifiers(ctrl = true, shift = true))
        assertEquals("Ctrl+Shift+T", MacroSteps.describe(step))
        assertEquals("Super+L", MacroSteps.describe(MacroStep.Keys("l", null, KeyModifiers(superKey = true))))
        assertEquals("PrintScreen", MacroSteps.describe(MacroStep.Keys(special = SpecialKey.PrintScreen)))
    }

    @Test
    fun typedTextIsNeverShown() {
        assertEquals("Type 6 characters", MacroSteps.describe(MacroStep.Text("hunter")))
        assertEquals("Type 1 character", MacroSteps.describe(MacroStep.Text("x")))
    }

    @Test
    fun moveSwapsNeighboursAndIgnoresTheEnds() {
        val steps = listOf<MacroStep>(MacroStep.Delay(1), MacroStep.Delay(2), MacroStep.Delay(3))
        assertEquals(listOf(2L, 1L, 3L), MacroSteps.move(steps, 1, -1).map { (it as MacroStep.Delay).ms })
        assertEquals(steps, MacroSteps.move(steps, 0, -1))
        assertEquals(steps, MacroSteps.move(steps, 2, 1))
    }
}
