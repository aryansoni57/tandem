// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.plugin

import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginContextTest {
    private val sent = mutableListOf<NetworkPacket>()

    private fun context(peerIncoming: Set<String>) =
        PluginContext(
            deviceId = "dev",
            scope = CoroutineScope(Job() + Dispatchers.Unconfined),
            peerIncoming = { peerIncoming },
            sender = { packet ->
                sent += packet
                true
            },
        )

    private fun packet(type: String) = NetworkPacket(1, type, JsonObject(emptyMap()))

    @Test
    fun sendIsDroppedWhenPeerDidNotAdvertiseTheType() {
        val accepted = runBlocking { context(emptySet()).send(packet(PacketTypes.PING)) }
        assertFalse(accepted)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun sendGoesThroughWhenPeerAdvertisedTheType() {
        val accepted = runBlocking { context(setOf(PacketTypes.PING)).send(packet(PacketTypes.PING)) }
        assertTrue(accepted)
        assertEquals(listOf(PacketTypes.PING), sent.map { it.type })
    }

    @Test
    fun identityAndPairAreExemptFromTheGate() {
        runBlocking {
            context(emptySet()).send(packet(PacketTypes.IDENTITY))
            context(emptySet()).send(packet(PacketTypes.PAIR))
        }
        assertEquals(listOf(PacketTypes.IDENTITY, PacketTypes.PAIR), sent.map { it.type })
    }
}

class SendPolicyTest {
    private val sent = mutableListOf<NetworkPacket>()

    private fun context(policy: SendPolicy) =
        PluginContext(
            deviceId = "dev",
            scope = CoroutineScope(Job() + Dispatchers.Unconfined),
            peerIncoming = { setOf(PacketTypes.PING, PacketTypes.CLIPBOARD) },
            sender = { packet ->
                sent += packet
                true
            },
            policy = policy,
        )

    private fun packet(type: String) = NetworkPacket(1, type, JsonObject(emptyMap()))

    @Test
    fun aPolicyCanDropAPacketTheCapabilityGateAllows() {
        val dropClipboard = SendPolicy { _, p -> p.type != PacketTypes.CLIPBOARD }
        runBlocking {
            assertFalse(context(dropClipboard).send(packet(PacketTypes.CLIPBOARD)))
            assertTrue(context(dropClipboard).send(packet(PacketTypes.PING)))
        }
        assertEquals(listOf(PacketTypes.PING), sent.map { it.type })
    }

    @Test
    fun everyContributedPolicyMustAllow() {
        val denyAll = SendPolicy { _, _ -> false }
        val both = SendPolicies(setOf(SendPolicy.AllowAll, denyAll))
        assertFalse(both.allows("dev", packet(PacketTypes.PING)))
        assertTrue(SendPolicies(setOf(SendPolicy.AllowAll)).allows("dev", packet(PacketTypes.PING)))
        assertTrue(SendPolicies(emptySet()).allows("dev", packet(PacketTypes.PING)))
    }

    @Test
    fun identityAndPairAreNeverFiltered() {
        val denyAll = SendPolicies(setOf(SendPolicy { _, _ -> false }))
        assertTrue(denyAll.allows("dev", packet(PacketTypes.IDENTITY)))
        assertTrue(denyAll.allows("dev", packet(PacketTypes.PAIR)))
    }
}

class ActivityRecorderTest {
    @Test
    fun theEventsPluginIsTheSecondPartOfTheType() {
        assertEquals("sms", ActivityRecorder.pluginOf("kdeconnect.sms.messages"))
        assertEquals("ping", ActivityRecorder.pluginOf("kdeconnect.ping"))
        assertEquals("share", ActivityRecorder.pluginOf("kdeconnect.share.request"))
    }

    @Test
    fun aSentPacketIsRecordedAndADroppedOneIsNot() {
        val seen = mutableListOf<Triple<String, String, Boolean>>()
        val recorder = ActivityRecorder { device, type, outgoing -> seen += Triple(device, type, outgoing) }
        val context =
            PluginContext(
                deviceId = "dev",
                scope = CoroutineScope(Job() + Dispatchers.Unconfined),
                peerIncoming = { setOf(PacketTypes.PING) },
                sender = { true },
                activity = recorder,
            )
        runBlocking {
            context.send(NetworkPacket(1, PacketTypes.PING, JsonObject(emptyMap())))
            context.send(NetworkPacket(2, PacketTypes.CLIPBOARD, JsonObject(emptyMap())))
        }
        assertEquals(listOf(Triple("dev", PacketTypes.PING, true)), seen)
    }
}
