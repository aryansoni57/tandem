// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.protocol.body

import app.tandem.protocol.PacketTypes
import app.tandem.protocol.getBoolean
import app.tandem.protocol.getInt
import app.tandem.protocol.getString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun obj(text: String): JsonObject = Json.parseToJsonElement(text) as JsonObject

class LockBodyTest {
    @Test
    fun requestsUseTheDesktopFieldNames() {
        assertEquals(true, LockRequest.SetLocked(true).toJson().getBoolean("setLocked"))
        assertEquals(false, LockRequest.SetLocked(false).toJson().getBoolean("setLocked"))
        assertEquals(true, LockRequest.RequestState.toJson().getBoolean("requestLocked"))
        assertEquals(PacketTypes.LOCK_REQUEST, LockRequest.RequestState.toPacket().type)
    }

    @Test
    fun stateAndResultAreParsedIndependently() {
        assertEquals(LockState(true, null), LockState.parse(obj("""{"isLocked":true}""")))
        assertEquals(LockState(null, false), LockState.parse(obj("""{"lockResult":false}""")))
        assertEquals(LockState(null, null), LockState.parse(obj("{}")))
    }
}

class SystemVolumeBodyTest {
    @Test
    fun requestsUseTheDesktopFieldNames() {
        assertEquals(true, SystemVolumeRequest.RequestSinks.toJson().getBoolean("requestSinks"))
        val volume = SystemVolumeRequest.SetVolume("alsa", 42).toJson()
        assertEquals("alsa", volume.getString("name"))
        assertEquals(42, volume.getInt("volume"))
        assertEquals(true, SystemVolumeRequest.SetMuted("alsa", true).toJson().getBoolean("muted"))
        assertEquals(true, SystemVolumeRequest.Enable("alsa").toJson().getBoolean("enabled"))
        assertEquals(PacketTypes.SYSTEMVOLUME_REQUEST, SystemVolumeRequest.RequestSinks.toPacket().type)
    }

    @Test
    fun aSinkListAcceptsFractionalVolumesAndSkipsDamagedSinks() {
        val body =
            obj(
                """{"sinkList":[
                    {"name":"a","description":"Speakers","volume":32768.4,"maxVolume":65536,"muted":false,"enabled":true},
                    {"description":"no name","volume":1,"maxVolume":2},
                    {"name":"b","volume":10,"maxVolume":100,"muted":true}
                ]}""",
            )
        val list = SystemVolumeUpdate.parse(body) as SystemVolumeUpdate.SinkList
        assertEquals(listOf("a", "b"), list.sinks.map { it.name })
        assertEquals(VolumeSink("a", "Speakers", 32768, 65536, muted = false, enabled = true), list.sinks[0])
        assertEquals("b", list.sinks[1].description)
        assertTrue(list.sinks[1].muted)
    }

    @Test
    fun aChangeCarriesOnlyTheFieldsThatChanged() {
        val change = SystemVolumeUpdate.parse(obj("""{"name":"a","volume":7}""")) as SystemVolumeUpdate.Change
        assertEquals(SystemVolumeUpdate.Change("a", 7, null, null), change)
    }

    @Test
    fun aBodyWithoutAListOrANameIsNotAnUpdate() {
        assertNull(SystemVolumeUpdate.parse(obj("{}")))
    }
}

class RunCommandOutputTest {
    @Test
    fun outputChunksKeepStdoutAndStderrApart() {
        val chunk =
            RunCommandOutput.parse(
                obj("""{"commandOutput":true,"id":3,"stdout":["a","b"],"stderr":["e"]}"""),
            )
        assertEquals(RunCommandOutput.Chunk(3, listOf("a", "b"), listOf("e")), chunk)
    }

    @Test
    fun aFinishPacketCarriesTheExitCode() {
        val finished =
            RunCommandOutput.parse(obj("""{"commandFinished":true,"success":false,"exitCode":2,"id":3}"""))
        assertEquals(RunCommandOutput.Finished(3, false, 2), finished)
    }

    @Test
    fun packetsWithoutAnIdOrAKnownMarkerAreIgnored() {
        assertNull(RunCommandOutput.parse(obj("""{"commandOutput":true,"stdout":["a"]}""")))
        assertNull(RunCommandOutput.parse(obj("""{"id":1}""")))
    }
}
