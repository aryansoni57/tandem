// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.deck

import app.tandem.plugins.macro.MacroStep

/** Plain-language lines for the steps of a macro. Typed text is hidden: it may hold a secret. */
object MacroSteps {
    fun describe(step: MacroStep): String =
        when (step) {
            is MacroStep.Keys -> {
                val mods =
                    buildList {
                        if (step.modifiers.ctrl) add("Ctrl")
                        if (step.modifiers.alt) add("Alt")
                        if (step.modifiers.shift) add("Shift")
                        if (step.modifiers.superKey) add("Super")
                    }
                (mods + (step.key?.uppercase() ?: step.special?.name.orEmpty())).joinToString("+")
            }
            is MacroStep.Text -> "Type ${step.text.length} character${if (step.text.length == 1) "" else "s"}"
            is MacroStep.Command -> "Run ${step.name}"
            is MacroStep.Media -> "Media: ${step.action.name}"
            is MacroStep.Delay -> "Wait ${step.ms} ms"
        }

    /** Moves the step at [from] by [by] places. Returns the list unchanged when that would leave the list. */
    fun move(
        steps: List<MacroStep>,
        from: Int,
        by: Int,
    ): List<MacroStep> {
        val to = from + by
        if (from !in steps.indices || to !in steps.indices) return steps
        return steps.toMutableList().also { it.add(to, it.removeAt(from)) }
    }
}
