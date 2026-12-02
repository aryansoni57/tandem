// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.trust

import app.tandem.core.plugin.PluginRegistry
import app.tandem.core.plugin.SendPolicy
import app.tandem.protocol.NetworkPacket
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stops packets of a plugin that a limited pairing does not allow. Plugins that are not allowed are not
 * loaded either, but some features send through the device manager without a plugin, so this checks
 * every packet. A packet type that no plugin owns is let through.
 */
@Singleton
class PluginScopePolicy
    @Inject
    constructor(
        private val trust: TrustStore,
        private val registry: PluginRegistry,
    ) : SendPolicy {
        private val owners: Map<String, String> by lazy {
            buildMap {
                registry.all().forEach {
                        plugin ->
                    (plugin.incoming + plugin.outgoing).forEach { put(it, plugin.id) }
                }
            }
        }

        override fun allows(
            deviceId: String,
            packet: NetworkPacket,
        ): Boolean {
            val device = trust.get(deviceId) ?: return true
            if (GuestAccess.allowedPlugins(device) == null) return true
            val owner = owners[packet.type] ?: return true
            return GuestAccess.allows(device, owner)
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class PluginScopeModule {
    @Binds
    @IntoSet
    abstract fun policy(impl: PluginScopePolicy): SendPolicy
}
