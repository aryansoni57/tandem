// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.body

import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getLong
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Body of `kdeconnect.runcommand.output` from the desktop. [processId] is the desktop's counter
 * for one run, not the command key. Output arrives in chunks of up to five lines, then one
 * [Finished] packet.
 */
sealed interface RunCommandOutput {
    val processId: Long

    data class Chunk(
        override val processId: Long,
        val stdout: List<String>,
        val stderr: List<String>,
    ) : RunCommandOutput

    data class Finished(
        override val processId: Long,
        val success: Boolean,
        val exitCode: Int?,
    ) : RunCommandOutput

    companion object {
        /** Returns null for a packet that is neither output nor a finish marker, or has no process id. */
        fun parse(body: JsonObject): RunCommandOutput? {
            val id = body.getLong("id") ?: return null
            return when {
                body.getBoolean("commandFinished") == true ->
                    Finished(id, body.getBoolean("success") ?: false, body.getInt("exitCode"))
                body.getBoolean("commandOutput") == true ->
                    Chunk(id, lines(body["stdout"]), lines(body["stderr"]))
                else -> null
            }
        }

        private fun lines(element: kotlinx.serialization.json.JsonElement?): List<String> =
            (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    }
}
