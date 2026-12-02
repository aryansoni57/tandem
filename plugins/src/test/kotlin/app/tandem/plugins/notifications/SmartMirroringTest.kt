// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.notifications

import app.tandem.core.data.NotifDelivery
import app.tandem.core.data.NotifRule
import app.tandem.core.transfer.PayloadEndpoint
import app.tandem.plugins.FakePeerSender
import app.tandem.protocol.PacketTypes
import app.tandem.protocol.getString
import app.tandem.transport.PayloadProgress
import app.tandem.transport.TransferControl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream

private fun post(
    key: String = "k1",
    pkg: String = "com.chat",
) = NotificationSnapshot(
    key = key, packageName = pkg, appName = "Chat", title = "Maya", text = "hi", ticker = "Maya: hi",
    timeMs = 1L, isClearable = true, silent = false, ongoing = false, foregroundService = false,
    groupSummary = false, secret = false, actionTitles = emptyList(), replyId = null,
    groupName = null, conversation = false, iconPng = null,
)

class DeliveryRulesTest {
    private fun allows(
        delivery: NotifDelivery,
        screenOffOnly: Boolean = false,
        screenOn: Boolean = false,
        inUse: Boolean = false,
        quiet: Boolean = false,
    ) = DeliveryRules.allows(delivery, screenOffOnly, screenOn, inUse, quiet)

    @Test
    fun defaultFollowsTheGlobalSettings() {
        assertTrue(allows(NotifDelivery.DEFAULT))
        assertFalse(allows(NotifDelivery.DEFAULT, screenOffOnly = true, screenOn = true))
        assertTrue(allows(NotifDelivery.DEFAULT, screenOffOnly = true, screenOn = false))
        assertFalse(allows(NotifDelivery.DEFAULT, quiet = true))
    }

    @Test
    fun alwaysOverridesEverything() {
        assertTrue(allows(NotifDelivery.ALWAYS, screenOffOnly = true, screenOn = true, inUse = true, quiet = true))
    }

    @Test
    fun whenLockedNeedsAPhoneThatIsNotInUseAndNoQuietHours() {
        assertTrue(allows(NotifDelivery.WHEN_LOCKED, inUse = false))
        assertFalse(allows(NotifDelivery.WHEN_LOCKED, inUse = true))
        assertFalse(allows(NotifDelivery.WHEN_LOCKED, inUse = false, quiet = true))
    }
}

class QuietHoursTest {
    @Test
    fun aWindowWithinOneDay() {
        assertTrue(QuietHours.contains(13 * 60, 12 * 60, 14 * 60))
        assertFalse(QuietHours.contains(14 * 60, 12 * 60, 14 * 60))
        assertFalse(QuietHours.contains(11 * 60 + 59, 12 * 60, 14 * 60))
    }

    @Test
    fun aWindowThatCrossesMidnight() {
        val start = 22 * 60
        val end = 7 * 60
        assertTrue(QuietHours.contains(23 * 60, start, end))
        assertTrue(QuietHours.contains(0, start, end))
        assertTrue(QuietHours.contains(6 * 60 + 59, start, end))
        assertFalse(QuietHours.contains(7 * 60, start, end))
        assertFalse(QuietHours.contains(12 * 60, start, end))
    }

    @Test
    fun anEmptyWindowIsNeverQuiet() {
        assertFalse(QuietHours.contains(0, 600, 600))
    }
}

class BurstBundlerTest {
    @Test
    fun theFirstPostsOfABurstGoOutAndLaterOnesAreHeld() {
        val bundler = BurstBundler(threshold = 3, windowMs = 10_000)
        assertEquals(listOf(0, 0, 0, 1, 2), (0L..4L).map { bundler.onPost("a", it * 1_000) })
    }

    @Test
    fun aQuietGapEndsTheBurst() {
        val bundler = BurstBundler(threshold = 2, windowMs = 5_000)
        repeat(4) { bundler.onPost("a", it * 1_000L) }
        assertEquals(0, bundler.onPost("a", 60_000))
    }

    @Test
    fun appsAreCountedApart() {
        val bundler = BurstBundler(threshold = 1, windowMs = 10_000)
        assertEquals(0, bundler.onPost("a", 0))
        assertEquals(0, bundler.onPost("b", 1))
        assertEquals(1, bundler.onPost("a", 2))
    }
}

class SmartMirroringBridgeTest {
    private class Policy : NotificationPolicy {
        var delivery = NotifDelivery.DEFAULT
        var inUse = false
        var quiet = false
        var bundle = false

        override suspend fun ruleFor(packageName: String) = NotifRule.SYNC

        override suspend fun seen(snapshot: NotificationSnapshot) = Unit

        override suspend fun showOnLaptop() = true

        override suspend fun screenOffOnly() = false

        override fun isScreenOn() = inUse

        override suspend fun deliveryFor(packageName: String) = delivery

        override suspend fun quietNow() = quiet

        override fun isPhoneInUse() = inUse

        override suspend fun bundleBursts() = bundle
    }

    private val endpoint =
        object : PayloadEndpoint {
            override suspend fun send(
                deviceId: String,
                size: Long,
                source: InputStream,
                control: TransferControl,
                progress: PayloadProgress,
                announce: suspend (port: Int) -> Boolean,
            ): Long? = null

            override suspend fun receive(
                deviceId: String,
                port: Int,
                size: Long,
                sink: OutputStream,
                control: TransferControl,
                progress: PayloadProgress,
            ) = 0L
        }
    private val peers = FakePeerSender()
    private val policy = Policy()
    private var clock = 0L
    private val bridge =
        NotificationBridge(
            peers,
            endpoint,
            policy,
            NotificationMapper("app.tandem"),
            now = { clock },
        ) { listOf("dev1") }

    @Test
    fun whenLockedHoldsBackWhileThePhoneIsInUse() =
        runBlocking {
            policy.delivery = NotifDelivery.WHEN_LOCKED
            policy.inUse = true
            bridge.onPosted(post())
            assertTrue(peers.sent.isEmpty())
            policy.inUse = false
            bridge.onPosted(post())
            assertEquals(1, peers.sent.size)
        }

    @Test
    fun quietHoursHoldBackUnlessTheAppIsAlways() =
        runBlocking {
            policy.quiet = true
            bridge.onPosted(post())
            assertTrue(peers.sent.isEmpty())
            policy.delivery = NotifDelivery.ALWAYS
            bridge.onPosted(post())
            assertEquals(1, peers.sent.size)
        }

    @Test
    fun aBurstBecomesOneUpdatingSummary() =
        runBlocking {
            policy.bundle = true
            repeat(6) {
                clock = it * 500L
                bridge.onPosted(post(key = "k$it"))
            }
            val types = peers.sent.map { it.second.type }
            assertEquals(6, types.size)
            assertTrue(types.all { it == PacketTypes.NOTIFICATION })
            val summaries = peers.sent.map { it.second.body }.filter { it.getString("id") == "tandem-bundle:com.chat" }
            assertEquals(3, summaries.size)
            assertEquals("3 more from Chat", summaries.last().getString("title"))
        }

    @Test
    fun withoutBundlingEveryNotificationGoesOut() =
        runBlocking {
            repeat(6) { bridge.onPosted(post(key = "k$it")) }
            assertEquals(6, peers.sent.size)
            assertTrue(peers.sent.none { it.second.body.getString("id")!!.startsWith("tandem-bundle") })
        }
}
