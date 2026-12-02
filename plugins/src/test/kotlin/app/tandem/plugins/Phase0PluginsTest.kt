// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins

import app.tandem.plugins.lockdevice.LockDeviceController
import app.tandem.plugins.lockdevice.LockDevicePlugin
import app.tandem.plugins.lockdevice.LockDeviceState
import app.tandem.plugins.lockdevice.LockResult
import app.tandem.plugins.runcommand.RunCommandPlugin
import app.tandem.plugins.runcommand.RunCommandState
import app.tandem.plugins.systemvolume.SystemVolumeController
import app.tandem.plugins.systemvolume.SystemVolumePlugin
import app.tandem.plugins.systemvolume.SystemVolumeState
import app.tandem.protocol.NetworkPacket
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.body.RunCommandOutput
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getString
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun packet(
    type: String,
    body: String,
) = NetworkPacket(1, type, Json.parseToJsonElement(body) as JsonObject)

class LockDevicePluginTest {
    private val fake = FakeContext(setOf(PacketTypes.LOCK_REQUEST))
    private val state = LockDeviceState()
    private val plugin = LockDevicePlugin(fake.context, state)

    @Test
    fun linkOpenAsksForTheLockState() =
        runBlocking {
            plugin.onCreate()
            assertEquals(true, fake.sent.single().body.getBoolean("requestLocked"))
        }

    @Test
    fun aStateUpdatesTheMapAndDisconnectClearsIt() =
        runBlocking {
            assertTrue(plugin.onPacket(packet(PacketTypes.LOCK, """{"isLocked":true}""")))
            assertEquals(mapOf(FakeContext.DEVICE to true), state.states.value)
            plugin.onDestroy()
            assertTrue(state.states.value.isEmpty())
        }

    @Test
    fun otherPacketsAreNotHandled() =
        runBlocking {
            assertFalse(plugin.onPacket(packet(PacketTypes.PING, "{}")))
        }

    @Test
    fun aLockResultIsEmittedOnce() =
        runBlocking {
            val seen = mutableListOf<LockResult>()
            val job = launch(start = CoroutineStart.UNDISPATCHED) { state.lockResults.toList(seen) }
            plugin.onPacket(packet(PacketTypes.LOCK, """{"lockResult":false}"""))
            yield()
            job.cancel()
            assertEquals(listOf(LockResult(FakeContext.DEVICE, false)), seen)
        }

    @Test
    fun theControllerSendsSetLockedToTheDevice() =
        runBlocking {
            val peers = FakePeerSender()
            assertTrue(LockDeviceController(peers).setLocked("d1", true))
            val (device, sent) = peers.sent.single()
            assertEquals("d1", device)
            assertEquals(PacketTypes.LOCK_REQUEST, sent.type)
            assertEquals(true, sent.body.getBoolean("setLocked"))
        }

    @Test
    fun theControllerReportsAnUnreachableDevice() =
        runBlocking {
            assertFalse(LockDeviceController(FakePeerSender { false }).setLocked("d1", true))
        }
}

class SystemVolumePluginTest {
    private val fake = FakeContext(setOf(PacketTypes.SYSTEMVOLUME_REQUEST))
    private val state = SystemVolumeState()
    private val plugin = SystemVolumePlugin(fake.context, state)

    private val list =
        packet(
            PacketTypes.SYSTEMVOLUME,
            """{"sinkList":[{"name":"a","description":"A","volume":10,"maxVolume":100,""" +
                """"muted":false,"enabled":true}]}""",
        )

    @Test
    fun linkOpenAsksForTheSinks() =
        runBlocking {
            plugin.onCreate()
            assertEquals(true, fake.sent.single().body.getBoolean("requestSinks"))
        }

    @Test
    fun aChangeUpdatesOneSinkInPlace() =
        runBlocking {
            plugin.onPacket(list)
            plugin.onPacket(packet(PacketTypes.SYSTEMVOLUME, """{"name":"a","volume":55,"muted":true}"""))
            val sink = state.bySink.value.getValue(FakeContext.DEVICE).single()
            assertEquals(55, sink.volume)
            assertTrue(sink.muted)
            assertTrue(sink.enabled)
        }

    @Test
    fun aChangeBeforeTheListIsIgnored() =
        runBlocking {
            plugin.onPacket(packet(PacketTypes.SYSTEMVOLUME, """{"name":"a","volume":55}"""))
            assertTrue(state.bySink.value.isEmpty())
        }

    @Test
    fun disconnectClearsTheSinks() =
        runBlocking {
            plugin.onPacket(list)
            plugin.onDestroy()
            assertTrue(state.bySink.value.isEmpty())
        }

    @Test
    fun theControllerSendsVolumeToTheDevice() =
        runBlocking {
            val peers = FakePeerSender()
            assertTrue(SystemVolumeController(peers).setVolume("d1", "a", 30))
            val (device, sent) = peers.sent.single()
            assertEquals("d1", device)
            assertEquals(PacketTypes.SYSTEMVOLUME_REQUEST, sent.type)
            assertEquals("a", sent.body.getString("name"))
            assertEquals(30, sent.body.getInt("volume"))
        }
}

class RunCommandOutputPluginTest {
    private val fake = FakeContext(setOf(PacketTypes.RUNCOMMAND_REQUEST))
    private val state = RunCommandState()
    private val plugin = RunCommandPlugin(fake.context, state)

    @Test
    fun outputPacketsReachCollectors() =
        runBlocking {
            val seen = mutableListOf<RunCommandOutput>()
            val job = launch(start = CoroutineStart.UNDISPATCHED) { state.output.collect { seen += it.output } }
            val chunk = """{"commandOutput":true,"id":1,"stdout":["hi"],"stderr":[]}"""
            val finish = """{"commandFinished":true,"success":true,"exitCode":0,"id":1}"""
            plugin.onPacket(packet(PacketTypes.RUNCOMMAND_OUTPUT, chunk))
            plugin.onPacket(packet(PacketTypes.RUNCOMMAND_OUTPUT, finish))
            yield()
            job.cancel()
            assertEquals(
                listOf(RunCommandOutput.Chunk(1, listOf("hi"), emptyList()), RunCommandOutput.Finished(1, true, 0)),
                seen,
            )
        }

    @Test
    fun anOutputPacketWithoutAnIdIsNotHandled() =
        runBlocking {
            assertFalse(plugin.onPacket(packet(PacketTypes.RUNCOMMAND_OUTPUT, """{"commandOutput":true}""")))
        }
}
