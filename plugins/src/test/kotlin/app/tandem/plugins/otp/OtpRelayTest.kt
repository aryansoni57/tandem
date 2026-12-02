// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.otp

import app.tandem.plugins.FakePeerSender
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.getString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpRelayTest {
    private val peers = FakePeerSender { it != "offline" }
    private val notified = mutableListOf<List<String>>()
    private var config = OtpConfig(enabled = true, apps = setOf("com.bank"))
    private var clock = 1_000L

    private fun relay(
        connected: List<String> = listOf("a", "b"),
        clearDelayMs: Long = 60_000,
    ) = OtpRelay(
        config = { config },
        peers = peers,
        connectedDevices = { connected },
        notifier = { notified += it },
        scope = CoroutineScope(Job() + Dispatchers.Default),
        now = { clock },
        clearDelayMs = clearDelayMs,
    )

    private fun contents() = peers.sent.map { it.first to it.second.body.getString("content") }

    @Test
    fun aCodeInATextGoesToEveryConnectedDevice() =
        runBlocking {
            assertTrue(relay().onSms("Your verification code is 483920"))
            assertEquals(listOf("a" to "483920", "b" to "483920"), contents())
            assertTrue(peers.sent.all { it.second.type == PacketTypes.CLIPBOARD })
            assertEquals(listOf(listOf("a", "b")), notified)
        }

    @Test
    fun nothingIsSentWhileRelayingIsOff() =
        runBlocking {
            config = config.copy(enabled = false)
            assertFalse(relay().onSms("Your verification code is 483920"))
            assertTrue(peers.sent.isEmpty())
        }

    @Test
    fun textsAreSkippedWhenTheTextSourceIsOff() =
        runBlocking {
            config = config.copy(sms = false)
            assertFalse(relay().onSms("Your verification code is 483920"))
        }

    @Test
    fun onlyAllowedAppsAreScanned() =
        runBlocking {
            val relay = relay()
            assertFalse(relay.onNotification("com.other", "Code", "Your OTP is 123789"))
            assertTrue(relay.onNotification("com.bank", "Bank", "Your OTP is 123789"))
            assertEquals("123789", contents().first().second)
        }

    @Test
    fun aMessageWithoutACodeSendsNothing() =
        runBlocking {
            assertFalse(relay().onSms("Hi, are you free for lunch at 12?"))
            assertTrue(peers.sent.isEmpty())
        }

    @Test
    fun targetsLimitWhoGetsTheCode() =
        runBlocking {
            config = config.copy(targets = setOf("b"))
            relay().onSms("Your code is 5519")
            assertEquals(listOf("b" to "5519"), contents())
        }

    @Test
    fun anUnreachableDeviceIsLeftOutOfTheNotice() =
        runBlocking {
            relay(connected = listOf("a", "offline")).onSms("Your code is 5519")
            assertEquals(listOf(listOf("a")), notified)
        }

    @Test
    fun noNoticeWhenNobodyAccepted() =
        runBlocking {
            assertFalse(relay(connected = listOf("offline")).onSms("Your code is 5519"))
            assertTrue(notified.isEmpty())
        }

    @Test
    fun theSameCodeTwiceInAShortTimeIsSentOnce() =
        runBlocking {
            val relay = relay(connected = listOf("a"))
            assertTrue(relay.onSms("Your code is 5519"))
            clock += 5_000
            assertFalse(relay.onNotification("com.bank", "Bank", "Your code is 5519"))
            clock += 60_000
            assertTrue(relay.onSms("Your code is 5519"))
            assertEquals(2, peers.sent.size)
        }

    @Test
    fun undoSendsAnEmptyClipboardOnce() =
        runBlocking {
            val relay = relay(connected = listOf("a"))
            relay.onSms("Your code is 5519")
            assertTrue(relay.undo())
            assertEquals(listOf("a" to "5519", "a" to ""), contents())
            assertFalse(relay.undo())
        }

    @Test
    fun autoClearSendsAnEmptyClipboardAfterTheDelay() =
        runBlocking {
            config = config.copy(autoClear = true)
            relay(connected = listOf("a"), clearDelayMs = 20).onSms("Your code is 5519")
            repeat(100) { if (peers.sent.size < 2) delay(20) }
            assertEquals(listOf("a" to "5519", "a" to ""), contents())
        }

    @Test
    fun autoClearIsSkippedAfterAnUndo() =
        runBlocking {
            config = config.copy(autoClear = true)
            val relay = relay(connected = listOf("a"), clearDelayMs = 50)
            relay.onSms("Your code is 5519")
            relay.undo()
            delay(200)
            assertEquals(2, peers.sent.size)
        }
}
