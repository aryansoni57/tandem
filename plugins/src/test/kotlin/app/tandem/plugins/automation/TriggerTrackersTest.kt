// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.automation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class ConnectionTrackerTest {
    @Test
    fun theFirstReadingIsOnlyABaseline() {
        val tracker = ConnectionTracker()
        assertTrue(tracker.update(setOf("a")).isEmpty())
        assertEquals(listOf<TriggerEvent>(TriggerEvent.DeviceConnected("b")), tracker.update(setOf("a", "b")))
        assertEquals(listOf<TriggerEvent>(TriggerEvent.DeviceDisconnected("a")), tracker.update(setOf("b")))
        assertTrue(tracker.update(setOf("b")).isEmpty())
    }
}

class BatteryTrackerTest {
    @Test
    fun chargingAndLevelChangesBecomeEvents() {
        val tracker = BatteryTracker()
        assertTrue(tracker.update(50, false).isEmpty())
        assertEquals(listOf<TriggerEvent>(TriggerEvent.BatteryChanged(50, 49)), tracker.update(49, false))
        assertEquals(
            listOf(TriggerEvent.ChargingChanged(true), TriggerEvent.BatteryChanged(49, 50)),
            tracker.update(50, true),
        )
        assertTrue(tracker.update(50, true).isEmpty())
    }
}

class SsidTrackerTest {
    @Test
    fun enteringAndLeavingANetwork() {
        val tracker = SsidTracker()
        assertTrue(tracker.update("Home").isEmpty())
        assertEquals(listOf<TriggerEvent>(TriggerEvent.WifiLeft("Home")), tracker.update(null))
        assertEquals(listOf<TriggerEvent>(TriggerEvent.WifiEntered("Work")), tracker.update("Work"))
        assertEquals(
            listOf(TriggerEvent.WifiLeft("Work"), TriggerEvent.WifiEntered("Home")),
            tracker.update("Home"),
        )
        assertTrue(tracker.update("Home").isEmpty())
    }
}

class ScreenOffTimersTest {
    @Test
    fun checkpointsFollowTheScreenOffAndStopWhenTheScreenTurnsOn() =
        runBlocking {
            val events = CopyOnWriteArrayList<TriggerEvent>()
            val timers = ScreenOffTimers(CoroutineScope(Job() + Dispatchers.Default), { events += it }, unitMs = 20)
            timers.screenOff()
            delay(20L * 3)
            assertEquals(TriggerEvent.ScreenOff, events.first())
            timers.screenOn()
            val seen = events.size
            delay(400)
            assertEquals(seen, events.size)
            assertTrue(events.drop(1).all { it is TriggerEvent.ScreenOffFor })
            assertEquals(listOf(1, 2), events.filterIsInstance<TriggerEvent.ScreenOffFor>().map { it.minutes }.take(2))
        }

    @Test
    fun aSecondScreenOffRestartsTheCount() =
        runBlocking {
            val events = CopyOnWriteArrayList<TriggerEvent>()
            val timers = ScreenOffTimers(CoroutineScope(Job() + Dispatchers.Default), { events += it }, unitMs = 40)
            timers.screenOff()
            delay(60)
            timers.screenOff()
            delay(60)
            timers.screenOn()
            assertEquals(2, events.count { it is TriggerEvent.ScreenOff })
            // The first run reached minute 1 before the restart. Its minute 2 never comes: the restart cancelled it.
            assertTrue(events.filterIsInstance<TriggerEvent.ScreenOffFor>().none { it.minutes == 2 })
        }
}

class NextTimeTest {
    private val dayMs = 24 * 60 * 60_000L

    @Test
    fun theEarliestUpcomingMinuteWins() {
        // 10:00 now; 09:00 is tomorrow, 12:00 and 23:00 are today.
        val result = NextTime.after(10 * 60 * 60_000L, 0, dayMs, setOf(9 * 60, 12 * 60, 23 * 60))
        assertEquals(12 * 60, result!!.first)
        assertEquals(2 * 60 * 60_000L, result.second)
    }

    @Test
    fun aPassedMinuteWrapsToTomorrow() {
        val result = NextTime.after(23 * 60 * 60_000L, 0, dayMs, setOf(60))
        assertEquals(60, result!!.first)
        assertEquals(2 * 60 * 60_000L, result.second)
    }

    @Test
    fun theMinuteRightNowIsNotDueAgain() {
        val result = NextTime.after(60 * 60_000L, 0, dayMs, setOf(60))
        assertEquals(dayMs, result!!.second)
    }

    @Test
    fun noMinutesGiveNothing() {
        assertNull(NextTime.after(0, 0, dayMs, emptySet()))
    }
}

class CleanSsidTest {
    @Test
    fun quotesAndPlaceholdersAreRemoved() {
        assertEquals("Home", cleanSsid("\"Home\""))
        assertEquals("Home", cleanSsid(" Home "))
        assertNull(cleanSsid("<unknown ssid>"))
        assertNull(cleanSsid("\"\""))
        assertNull(cleanSsid(null))
    }
}
