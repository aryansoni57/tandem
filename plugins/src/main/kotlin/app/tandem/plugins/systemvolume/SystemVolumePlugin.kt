// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.systemvolume

import app.tandem.core.device.PeerSender
import app.tandem.core.plugin.Plugin
import app.tandem.core.plugin.PluginContext
import app.tandem.core.plugin.PluginDescriptor
import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.body.SystemVolumeRequest
import app.tandem.protocol.body.SystemVolumeUpdate
import app.tandem.protocol.body.VolumeSink
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** The audio sinks of each connected desktop. A device is absent until its list arrives, and again after it disconnects. */
@Singleton
class SystemVolumeState
    @Inject
    constructor() {
        private val sinks = MutableStateFlow<Map<String, List<VolumeSink>>>(emptyMap())

        /** Device id to its sinks, in the desktop's order. */
        val bySink: StateFlow<Map<String, List<VolumeSink>>> = sinks.asStateFlow()

        fun update(
            deviceId: String,
            update: SystemVolumeUpdate,
        ) {
            when (update) {
                is SystemVolumeUpdate.SinkList -> sinks.update { it + (deviceId to update.sinks) }
                is SystemVolumeUpdate.Change ->
                    sinks.update { all ->
                        val current = all[deviceId] ?: return@update all
                        all + (deviceId to current.map { if (it.name == update.name) it.apply(update) else it })
                    }
            }
        }

        fun clear(deviceId: String) {
            sinks.update { it - deviceId }
        }

        private fun VolumeSink.apply(change: SystemVolumeUpdate.Change): VolumeSink =
            copy(
                volume = change.volume ?: volume,
                muted = change.muted ?: muted,
                enabled = change.enabled ?: enabled,
            )
    }

/** Asks for the sink list when the link opens and keeps [SystemVolumeState] current. */
class SystemVolumePlugin(
    private val context: PluginContext,
    private val state: SystemVolumeState,
) : Plugin {
    override suspend fun onCreate() {
        context.send(SystemVolumeRequest.RequestSinks.toPacket())
    }

    override suspend fun onPacket(packet: NetworkPacket): Boolean {
        if (packet.type != PacketTypes.SYSTEMVOLUME) return false
        val update = SystemVolumeUpdate.parse(packet.body) ?: return false
        state.update(context.deviceId, update)
        return true
    }

    override suspend fun onDestroy() {
        state.clear(context.deviceId)
    }
}

/** Changes the volume of a connected desktop. False when the device is not connected or does not accept it. */
class SystemVolumeController(
    private val peers: PeerSender,
) {
    suspend fun refresh(deviceId: String): Boolean = send(deviceId, SystemVolumeRequest.RequestSinks)

    suspend fun setVolume(
        deviceId: String,
        sink: String,
        volume: Int,
    ): Boolean = send(deviceId, SystemVolumeRequest.SetVolume(sink, volume))

    suspend fun setMuted(
        deviceId: String,
        sink: String,
        muted: Boolean,
    ): Boolean = send(deviceId, SystemVolumeRequest.SetMuted(sink, muted))

    suspend fun makeDefault(
        deviceId: String,
        sink: String,
    ): Boolean = send(deviceId, SystemVolumeRequest.Enable(sink))

    private suspend fun send(
        deviceId: String,
        request: SystemVolumeRequest,
    ): Boolean = peers.sendPacket(deviceId, request.toPacket())
}

object SystemVolumeDescriptor {
    fun create(state: SystemVolumeState): PluginDescriptor =
        PluginDescriptor(
            id = "systemvolume",
            incoming = setOf(PacketTypes.SYSTEMVOLUME),
            outgoing = setOf(PacketTypes.SYSTEMVOLUME_REQUEST),
            requiredPermissions = emptyList(),
            factory = { SystemVolumePlugin(it, state) },
        )
}

@Module
@InstallIn(SingletonComponent::class)
object SystemVolumeModule {
    @Provides
    @IntoSet
    fun descriptor(state: SystemVolumeState): PluginDescriptor = SystemVolumeDescriptor.create(state)

    @Provides
    @Singleton
    fun controller(
        // Lazy: PeerSender is the DeviceManager, which builds the plugin registry.
        peers: dagger.Lazy<PeerSender>,
    ): SystemVolumeController =
        SystemVolumeController(
            object : PeerSender {
                override suspend fun sendPacket(
                    deviceId: String,
                    packet: NetworkPacket,
                ): Boolean = peers.get().sendPacket(deviceId, packet)
            },
        )
}
