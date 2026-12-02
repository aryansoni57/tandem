// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.body

import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.getBoolean
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** What the phone sends in `kdeconnect.lock.request`. */
sealed interface LockRequest {
    /** Asks the desktop to lock or unlock its session. */
    data class SetLocked(val locked: Boolean) : LockRequest

    /** Asks the desktop to report its lock state. */
    data object RequestState : LockRequest

    fun toJson(): JsonObject =
        buildJsonObject {
            when (this@LockRequest) {
                is SetLocked -> put("setLocked", locked)
                RequestState -> put("requestLocked", true)
            }
        }

    fun toPacket(id: Long = System.currentTimeMillis()): NetworkPacket =
        NetworkPacket(id, PacketTypes.LOCK_REQUEST, toJson())
}

/**
 * Body of `kdeconnect.lock` from the desktop. [isLocked] is the session state, [lockResult] is
 * the answer to a `setLocked` request. Either is null when the packet does not carry it.
 */
data class LockState(
    val isLocked: Boolean?,
    val lockResult: Boolean?,
) {
    companion object {
        fun parse(body: JsonObject): LockState = LockState(body.getBoolean("isLocked"), body.getBoolean("lockResult"))
    }
}
