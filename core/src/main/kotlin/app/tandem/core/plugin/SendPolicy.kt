// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.plugin

import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Decides whether a packet may leave the phone for a device. Runs after the capability gate,
 * for plugin sends and for sends through [app.tandem.core.device.PeerSender]. A dropped packet
 * is not queued. Features contribute policies with @IntoSet.
 */
fun interface SendPolicy {
    fun allows(
        deviceId: String,
        packet: NetworkPacket,
    ): Boolean

    companion object {
        val AllowAll: SendPolicy = SendPolicy { _, _ -> true }
    }
}

/**
 * All contributed policies as one. A packet goes out only when every policy allows it.
 * Identity and pair packets are never filtered, so a policy cannot break pairing or discovery.
 */
@Singleton
class SendPolicies
    @Inject
    constructor(
        private val policies: Set<@JvmSuppressWildcards SendPolicy>,
    ) : SendPolicy {
        override fun allows(
            deviceId: String,
            packet: NetworkPacket,
        ): Boolean = packet.type in PacketTypes.UNPAIRED_ALLOWED || policies.all { it.allows(deviceId, packet) }
    }

/** Declares the multibound set so that an empty set still injects. */
@Module
@InstallIn(SingletonComponent::class)
abstract class SendPolicyModule {
    @Multibinds
    abstract fun sendPolicies(): Set<@JvmSuppressWildcards SendPolicy>
}
