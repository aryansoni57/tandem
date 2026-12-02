// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.trust

import app.tandem.core.data.TrustedDeviceDao
import app.tandem.core.data.TrustedDeviceEntity
import app.tandem.core.plugin.Plugin
import app.tandem.core.plugin.PluginContext
import app.tandem.core.plugin.PluginDescriptor
import app.tandem.core.plugin.PluginHost
import app.tandem.core.plugin.PluginRegistry
import app.tandem.protocol.DeviceType
import app.tandem.protocol.Identity
import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class MemoryDao : TrustedDeviceDao {
    val rows = LinkedHashMap<String, TrustedDeviceEntity>()

    override suspend fun all() = rows.values.toList()

    override suspend fun upsert(entity: TrustedDeviceEntity) {
        rows[entity.id] = entity
    }

    override suspend fun delete(id: String) {
        rows.remove(id)
    }

    override suspend fun deleteAll() = rows.clear()

    override suspend fun count() = rows.size
}

private fun device(
    id: String = "d1",
    expiresAt: Long? = null,
    allowed: String? = null,
) = TrustedDeviceEntity(id, "Laptop", "desktop", byteArrayOf(1), "abc", 8, 0, 0, null, expiresAt, allowed)

class GuestAccessTest {
    @Test
    fun aPairingWithoutLimitsNeverExpiresAndAllowsEverything() {
        val plain = device()
        assertFalse(GuestAccess.isExpired(plain, Long.MAX_VALUE))
        assertNull(GuestAccess.allowedPlugins(plain))
        assertTrue(GuestAccess.allows(plain, "anything"))
    }

    @Test
    fun aGuestExpiresAtItsTime() {
        val guest = device(expiresAt = 1_000)
        assertFalse(GuestAccess.isExpired(guest, 999))
        assertTrue(GuestAccess.isExpired(guest, 1_000))
    }

    @Test
    fun scopesRoundTripAndAnEmptyScopeAllowsNothing() {
        assertEquals(setOf("ping", "share"), GuestAccess.decode(GuestAccess.encode(setOf("share", "ping"))))
        assertEquals("ping,share", GuestAccess.encode(setOf("share", "ping")))
        assertNull(GuestAccess.encode(null))
        val none = device(allowed = GuestAccess.encode(emptySet()))
        assertEquals(emptySet<String>(), GuestAccess.allowedPlugins(none))
        assertFalse(GuestAccess.allows(none, "ping"))
    }

    @Test
    fun expiryCountsFromTheStartAndNullMeansNever() {
        assertEquals(5_000L, GuestAccess.expiryFor(1_000, 4_000))
        assertNull(GuestAccess.expiryFor(1_000, null))
    }
}

class PluginScopeTest {
    private val dao = MemoryDao()
    private val trust = TrustStore(dao)

    private val built = mutableListOf<String>()

    private fun descriptor(
        id: String,
        vararg types: String,
    ) = PluginDescriptor(id, types.toSet(), types.toSet(), emptyList()) {
        built += id
        object : Plugin {
            override suspend fun onPacket(packet: NetworkPacket) = false
        }
    }

    private val registry =
        PluginRegistry(
            setOf(
                descriptor("ping", PacketTypes.PING),
                descriptor("clipboard", PacketTypes.CLIPBOARD),
                descriptor("notifications", PacketTypes.NOTIFICATION),
            ),
        )

    private fun packet(type: String) = NetworkPacket(1, type, JsonObject(emptyMap()))

    @Test
    fun aLimitedDeviceGetsOnlyItsPluginsAndUnlimitedOnesGetAll() =
        runBlocking {
            trust.store(device("a", allowed = "ping"))
            trust.store(device("b"))
            val policy = PluginScopePolicy(trust, registry)
            assertTrue(policy.allows("a", packet(PacketTypes.PING)))
            assertFalse(policy.allows("a", packet(PacketTypes.CLIPBOARD)))
            assertFalse(policy.allows("a", packet(PacketTypes.NOTIFICATION)))
            assertTrue(policy.allows("b", packet(PacketTypes.CLIPBOARD)))
        }

    @Test
    fun unknownPacketTypesAndUnknownDevicesAreLetThrough() =
        runBlocking {
            trust.store(device("a", allowed = ""))
            val policy = PluginScopePolicy(trust, registry)
            assertTrue(policy.allows("a", packet("kdeconnect.nobody.owns.this")))
            assertTrue(policy.allows("stranger", packet(PacketTypes.CLIPBOARD)))
            assertFalse(policy.allows("a", packet(PacketTypes.PING)))
        }

    @Test
    fun onlyAllowedPluginsAreLoaded() =
        runBlocking {
            trust.store(device("a", allowed = "ping,clipboard"))
            val peer =
                Identity(
                    deviceId = "a",
                    deviceName = "Laptop",
                    deviceType = DeviceType.DESKTOP,
                    protocolVersion = 8,
                    incomingCapabilities = setOf(PacketTypes.PING, PacketTypes.CLIPBOARD, PacketTypes.NOTIFICATION),
                    outgoingCapabilities = setOf(PacketTypes.PING, PacketTypes.CLIPBOARD, PacketTypes.NOTIFICATION),
                )
            val context =
                PluginContext("a", CoroutineScope(Job()), { emptySet() }, { true })
            PluginHost(registry, trust).instantiate(peer, paired = true) { context }
            assertEquals(listOf("clipboard", "ping"), built)
        }
}
