// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.macro

import app.tandem.protocol.body.KeyModifiers
import app.tandem.protocol.body.MprisAction
import app.tandem.protocol.body.SpecialKey
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getLong
import app.tandem.protocol.getString
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** One step of a macro. A macro runs its steps in order. */
sealed interface MacroStep {
    /**
     * A key press with modifiers, such as Ctrl+Shift+T. Exactly one of [key] (a typed character) and
     * [special] (a key with no text form) is set.
     */
    data class Keys(
        val key: String? = null,
        val special: SpecialKey? = null,
        val modifiers: KeyModifiers = KeyModifiers(),
    ) : MacroStep

    /** Typed text. The text may be sensitive: it is never logged. */
    data class Text(val text: String) : MacroStep

    /** A command from the laptop's command list. [name] and [command] are kept to classify it offline. */
    data class Command(val key: String, val name: String, val command: String) : MacroStep

    data class Media(val action: MprisAction) : MacroStep

    data class Delay(val ms: Long) : MacroStep
}

/** A named macro as shown on the deck. [deviceId] null means the connected laptop. */
data class Macro(
    val id: Long,
    val label: String,
    val icon: String,
    val steps: List<MacroStep>,
    val deviceId: String? = null,
    val position: Int = 0,
)

/** Reads and writes the steps of a macro as JSON text, for the database. A damaged step is skipped. */
object MacroCodec {
    const val MAX_DELAY_MS = 10_000L

    fun encode(steps: List<MacroStep>): String = JsonArray(steps.map(::encodeStep)).toString()

    fun decode(text: String): List<MacroStep> {
        val array =
            try {
                Json.parseToJsonElement(text) as? JsonArray
            } catch (_: SerializationException) {
                null
            } ?: return emptyList()
        return array.mapNotNull { (it as? JsonObject)?.let(::decodeStep) }
    }

    private fun encodeStep(step: MacroStep): JsonObject =
        buildJsonObject {
            when (step) {
                is MacroStep.Keys -> {
                    put("type", "keys")
                    step.key?.let { put("key", it) }
                    step.special?.let { put("special", it.name) }
                    if (step.modifiers.ctrl) put("ctrl", true)
                    if (step.modifiers.alt) put("alt", true)
                    if (step.modifiers.shift) put("shift", true)
                    if (step.modifiers.superKey) put("super", true)
                }
                is MacroStep.Text -> {
                    put("type", "text")
                    put("text", step.text)
                }
                is MacroStep.Command -> {
                    put("type", "command")
                    put("key", step.key)
                    put("name", step.name)
                    put("command", step.command)
                }
                is MacroStep.Media -> {
                    put("type", "media")
                    put("action", step.action.name)
                }
                is MacroStep.Delay -> {
                    put("type", "delay")
                    put("ms", step.ms)
                }
            }
        }

    private fun decodeStep(obj: JsonObject): MacroStep? =
        when (obj.getString("type")) {
            "keys" -> {
                val key = obj.getString("key")?.takeIf { it.isNotEmpty() }
                val special =
                    obj.getString("special")?.let { name -> SpecialKey.entries.firstOrNull { it.name == name } }
                val mods =
                    KeyModifiers(
                        ctrl = obj.getBoolean("ctrl") == true,
                        alt = obj.getBoolean("alt") == true,
                        shift = obj.getBoolean("shift") == true,
                        superKey = obj.getBoolean("super") == true,
                    )
                // Exactly one of key and special.
                if ((key == null) == (special == null)) null else MacroStep.Keys(key, special, mods)
            }
            "text" -> obj.getString("text")?.takeIf { it.isNotEmpty() }?.let(MacroStep::Text)
            "command" -> {
                val key = obj.getString("key")
                key?.let { MacroStep.Command(it, obj.getString("name") ?: it, obj.getString("command").orEmpty()) }
            }
            "media" ->
                obj.getString("action")?.let { name -> MprisAction.entries.firstOrNull { it.name == name } }
                    ?.let(MacroStep::Media)
            "delay" -> obj.getLong("ms")?.let { MacroStep.Delay(it.coerceIn(0, MAX_DELAY_MS)) }
            else -> null
        }
}

/** Ready-made macros the editor offers. Each is a plain list of steps the user can change. */
object MacroPresets {
    private fun ctrl(key: String) = MacroStep.Keys(key = key, modifiers = KeyModifiers(ctrl = true))

    val all: List<Macro> =
        listOf(
            Macro(0, "Copy", "copy", listOf(ctrl("c"))),
            Macro(0, "Paste", "paste", listOf(ctrl("v"))),
            Macro(0, "Undo", "undo", listOf(ctrl("z"))),
            Macro(0, "New tab", "tab", listOf(ctrl("t"))),
            Macro(0, "Close tab", "close", listOf(ctrl("w"))),
            Macro(0, "Screenshot", "screenshot", listOf(MacroStep.Keys(special = SpecialKey.PrintScreen))),
            Macro(
                0,
                "Lock screen",
                "lock",
                listOf(MacroStep.Keys(key = "l", modifiers = KeyModifiers(superKey = true))),
            ),
            Macro(0, "Play / pause", "media", listOf(MacroStep.Media(MprisAction.PlayPause))),
        )
}
