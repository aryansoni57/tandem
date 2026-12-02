// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.status

import app.tandem.core.device.BatteryState
import app.tandem.core.device.DeviceState
import app.tandem.plugins.mpris.MprisNowPlaying
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LaptopStatusTest {
    private val laptop = DeviceState(deviceId = "a", name = "Work", paired = true, reachable = true)
    private val batteries = mapOf("a" to BatteryState(level = 64, charging = true))

    @Test
    fun noPairedDeviceGivesNoStatus() {
        assertNull(LaptopStatus.pick(listOf(laptop.copy(paired = false)), emptyMap(), emptyMap(), null))
        assertNull(LaptopStatus.pick(emptyList(), emptyMap(), emptyMap(), null))
    }

    @Test
    fun aConnectedLaptopShowsEverythingItReported() {
        val media = MprisNowPlaying("a", "Player", title = "Song", artist = "Band", isPlaying = true)
        val status = LaptopStatus.pick(listOf(laptop), batteries, mapOf("a" to true), media)!!
        assertEquals(64, status.batteryPercent)
        assertEquals(true, status.charging)
        assertEquals(true, status.locked)
        assertEquals("Song - Band", status.nowPlaying)
        assertTrue(status.playing)
    }

    @Test
    fun fieldsTheLaptopDidNotReportStayNull() {
        val status = LaptopStatus.pick(listOf(laptop), emptyMap(), emptyMap(), null)!!
        assertNull(status.batteryPercent)
        assertNull(status.locked)
        assertNull(status.nowPlaying)
    }

    @Test
    fun aDisconnectedLaptopShowsNoOldData() {
        val away = laptop.copy(reachable = false)
        val status = LaptopStatus.pick(listOf(away), batteries, mapOf("a" to true), null)!!
        assertFalse(status.connected)
        assertNull(status.batteryPercent)
        assertNull(status.locked)
    }

    @Test
    fun aConnectedLaptopWinsOverADisconnectedOne() {
        val other = laptop.copy(deviceId = "b", name = "Home", reachable = false)
        assertEquals("a", LaptopStatus.pick(listOf(other, laptop), batteries, emptyMap(), null)!!.deviceId)
    }

    @Test
    fun mediaFromAnotherDeviceIsNotShown() {
        val media = MprisNowPlaying("zzz", "Player", title = "Song")
        assertNull(LaptopStatus.pick(listOf(laptop), batteries, emptyMap(), media)!!.nowPlaying)
    }
}

class BatteryAlertTrackerTest {
    private val tracker = BatteryAlertTracker { 15 }

    @Test
    fun warnsOncePerDrop() {
        assertFalse(tracker.shouldWarn("a", 40, false))
        assertTrue(tracker.shouldWarn("a", 14, false))
        assertFalse(tracker.shouldWarn("a", 13, false))
        assertFalse(tracker.shouldWarn("a", 12, false))
    }

    @Test
    fun staysQuietUntilTheLevelClimbsPastTheMargin() {
        tracker.shouldWarn("a", 14, false)
        assertFalse(tracker.shouldWarn("a", 17, false))
        assertFalse(tracker.shouldWarn("a", 14, false))
        assertFalse(tracker.shouldWarn("a", 20, false))
        assertTrue(tracker.shouldWarn("a", 14, false))
    }

    @Test
    fun chargingNeverWarnsAndResets() {
        assertFalse(tracker.shouldWarn("a", 5, true))
        assertTrue(tracker.shouldWarn("a", 5, false))
        assertFalse(tracker.shouldWarn("a", 6, true))
        assertTrue(tracker.shouldWarn("a", 5, false))
    }

    @Test
    fun devicesAreTrackedApart() {
        assertTrue(tracker.shouldWarn("a", 10, false))
        assertTrue(tracker.shouldWarn("b", 10, false))
    }
}
