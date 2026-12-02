// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.body

import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/** One audio output of the desktop. [name] is the key to send back in a request. */
data class VolumeSink(
    val name: String,
    val description: String,
    val volume: Int,
    val maxVolume: Int,
    val muted: Boolean,
    val enabled: Boolean,
)

/** What the phone sends in `kdeconnect.systemvolume.request`. */
sealed interface SystemVolumeRequest {
    /** Asks for the list of sinks. */
    data object RequestSinks : SystemVolumeRequest

    data class SetVolume(val sink: String, val volume: Int) : SystemVolumeRequest

    data class SetMuted(val sink: String, val muted: Boolean) : SystemVolumeRequest

    /** Makes the sink the default output. */
    data class Enable(val sink: String) : SystemVolumeRequest

    fun toJson(): JsonObject =
        buildJsonObject {
            when (val request = this@SystemVolumeRequest) {
                RequestSinks -> put("requestSinks", true)
                is SetVolume -> {
                    put("name", request.sink)
                    put("volume", request.volume)
                }
                is SetMuted -> {
                    put("name", request.sink)
                    put("muted", request.muted)
                }
                is Enable -> {
                    put("name", request.sink)
                    put("enabled", true)
                }
            }
        }

    fun toPacket(id: Long = System.currentTimeMillis()): NetworkPacket =
        NetworkPacket(id, PacketTypes.SYSTEMVOLUME_REQUEST, toJson())
}

/** Body of `kdeconnect.systemvolume` from the desktop: a full list, or a change to one sink. */
sealed interface SystemVolumeUpdate {
    data class SinkList(val sinks: List<VolumeSink>) : SystemVolumeUpdate

    /** A change to the sink [name]. A null field did not change. */
    data class Change(
        val name: String,
        val volume: Int?,
        val muted: Boolean?,
        val enabled: Boolean?,
    ) : SystemVolumeUpdate

    companion object {
        /** Returns null when the body is neither a list nor a change to a named sink. */
        fun parse(body: JsonObject): SystemVolumeUpdate? {
            val list = body["sinkList"] as? JsonArray
            if (list != null) return SinkList(list.mapNotNull(::parseSink))
            val name = body.getString("name") ?: return null
            return Change(name, body.getInt("volume"), body.getBoolean("muted"), body.getBoolean("enabled"))
        }

        /** The desktop sends volumes as numbers that may be fractional. A damaged sink is skipped. */
        private fun parseSink(element: kotlinx.serialization.json.JsonElement): VolumeSink? {
            val fields = element as? JsonObject ?: return null
            val name = fields.getString("name") ?: return null
            return VolumeSink(
                name = name,
                description = fields.getString("description") ?: name,
                volume = fields.number("volume") ?: return null,
                maxVolume = fields.number("maxVolume") ?: return null,
                muted = fields.getBoolean("muted") ?: false,
                enabled = fields.getBoolean("enabled") ?: false,
            )
        }

        private fun JsonObject.number(key: String): Int? = (this[key] as? JsonPrimitive)?.doubleOrNull?.roundToInt()
    }
}
