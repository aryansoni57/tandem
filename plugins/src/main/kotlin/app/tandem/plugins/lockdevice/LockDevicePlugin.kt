// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.lockdevice

import app.tandem.core.device.PeerSender
import app.tandem.core.plugin.Plugin
import app.tandem.core.plugin.PluginContext
import app.tandem.core.plugin.PluginDescriptor
import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.body.LockRequest
import app.tandem.protocol.body.LockState
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** The lock state of each connected desktop. A device is absent until it reports, and again after it disconnects. */
@Singleton
class LockDeviceState
    @Inject
    constructor() {
        private val locked = MutableStateFlow<Map<String, Boolean>>(emptyMap())
        private val results = MutableSharedFlow<LockResult>(extraBufferCapacity = 8)

        /** Device id to its lock state. */
        val states: StateFlow<Map<String, Boolean>> = locked.asStateFlow()

        /** Answers to lock requests, so the UI can tell success from failure. */
        val lockResults: SharedFlow<LockResult> = results.asSharedFlow()

        fun update(
            deviceId: String,
            state: LockState,
        ) {
            state.isLocked?.let { value -> locked.update { it + (deviceId to value) } }
            state.lockResult?.let { results.tryEmit(LockResult(deviceId, it)) }
        }

        fun clear(deviceId: String) {
            locked.update { it - deviceId }
        }
    }

/** The desktop's answer to a request to lock it. */
data class LockResult(val deviceId: String, val success: Boolean)

/** Asks for the lock state when the link opens and keeps [LockDeviceState] current. */
class LockDevicePlugin(
    private val context: PluginContext,
    private val state: LockDeviceState,
) : Plugin {
    override suspend fun onCreate() {
        context.send(LockRequest.RequestState.toPacket())
    }

    override suspend fun onPacket(packet: NetworkPacket): Boolean {
        if (packet.type != PacketTypes.LOCK) return false
        state.update(context.deviceId, LockState.parse(packet.body))
        return true
    }

    override suspend fun onDestroy() {
        state.clear(context.deviceId)
    }
}

/** Locks or unlocks a connected desktop. False when the device is not connected or does not accept it. */
class LockDeviceController(
    private val peers: PeerSender,
) {
    suspend fun setLocked(
        deviceId: String,
        locked: Boolean,
    ): Boolean = peers.sendPacket(deviceId, LockRequest.SetLocked(locked).toPacket())

    suspend fun refresh(deviceId: String): Boolean = peers.sendPacket(deviceId, LockRequest.RequestState.toPacket())
}

object LockDeviceDescriptor {
    fun create(state: LockDeviceState): PluginDescriptor =
        PluginDescriptor(
            id = "lockdevice",
            incoming = setOf(PacketTypes.LOCK),
            outgoing = setOf(PacketTypes.LOCK_REQUEST),
            requiredPermissions = emptyList(),
            factory = { LockDevicePlugin(it, state) },
        )
}

@Module
@InstallIn(SingletonComponent::class)
object LockDeviceModule {
    @Provides
    @IntoSet
    fun descriptor(state: LockDeviceState): PluginDescriptor = LockDeviceDescriptor.create(state)

    @Provides
    @Singleton
    fun controller(
        // Lazy: PeerSender is the DeviceManager, which builds the plugin registry.
        peers: dagger.Lazy<PeerSender>,
    ): LockDeviceController =
        LockDeviceController(
            object : PeerSender {
                override suspend fun sendPacket(
                    deviceId: String,
                    packet: NetworkPacket,
                ): Boolean = peers.get().sendPacket(deviceId, packet)
            },
        )
}
