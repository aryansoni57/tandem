// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.plugin

import app.tandem.core.trust.GuestAccess
import app.tandem.core.trust.TrustStore
import app.tandem.protocol.Capabilities
import app.tandem.protocol.Identity
import javax.inject.Inject
import javax.inject.Singleton

/** Creates the plugin instances that a peer's capabilities and pairing state allow. */
@Singleton
class PluginHost
    @Inject
    constructor(
        private val registry: PluginRegistry,
        private val trust: TrustStore,
    ) {
        fun instantiate(
            peer: Identity,
            paired: Boolean,
            context: (String) -> PluginContext,
        ): List<Plugin> {
            // A limited pairing loads only the plugins it allows.
            val allowed = trust.get(peer.deviceId)?.let(GuestAccess::allowedPlugins)
            return registry.all()
                .filter { allowed == null || it.id in allowed }
                .filter {
                    Capabilities.shouldLoad(
                        it.toCapabilitySpec(),
                        peerIncoming = peer.incomingCapabilities,
                        peerOutgoing = peer.outgoingCapabilities,
                        paired = paired,
                    )
                }
                .map { it.factory(context(peer.deviceId)) }
        }
    }
