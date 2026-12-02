// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.notifications

import app.tandem.core.data.NotifDelivery

/** Decides whether a posted notification goes to the laptop, from the app's delivery mode and the phone state. */
object DeliveryRules {
    fun allows(
        delivery: NotifDelivery,
        screenOffOnly: Boolean,
        screenOn: Boolean,
        phoneInUse: Boolean,
        quietNow: Boolean,
    ): Boolean =
        when (delivery) {
            NotifDelivery.ALWAYS -> true
            NotifDelivery.WHEN_LOCKED -> !phoneInUse && !quietNow
            NotifDelivery.DEFAULT -> !(screenOffOnly && screenOn) && !quietNow
        }
}

/** Quiet hours as minutes after midnight. A window may cross midnight, such as 22:00 to 07:00. */
object QuietHours {
    /** An empty window (start equal to end) is never quiet. */
    fun contains(
        minuteOfDay: Int,
        startMinute: Int,
        endMinute: Int,
    ): Boolean =
        when {
            startMinute == endMinute -> false
            startMinute < endMinute -> minuteOfDay in startMinute until endMinute
            else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
        }
}

/**
 * Spots a burst: more than [threshold] posts from one app within [windowMs]. The first posts of a
 * burst go out one by one; later ones are counted so a single summary can replace them.
 */
class BurstBundler(
    private val threshold: Int = 3,
    private val windowMs: Long = 10_000,
) {
    private val times = HashMap<String, ArrayDeque<Long>>()

    /** Counts a post. Returns the number of posts held back in this burst so far, or 0 when this one goes out. */
    @Synchronized
    fun onPost(
        packageName: String,
        now: Long,
    ): Int {
        val queue = times.getOrPut(packageName) { ArrayDeque() }
        while (queue.isNotEmpty() && now - queue.first() > windowMs) queue.removeFirst()
        queue.addLast(now)
        return (queue.size - threshold).coerceAtLeast(0)
    }
}
