// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.reach

import java.net.InetAddress

/** Picks the addresses to try when a paired laptop is not on the local network. */
object ReachPlanner {
    private val ipv4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    private val ipv6 = Regex("""^[0-9a-fA-F:.]+$""")

    /**
     * An address typed as numbers, or null. Names are refused on purpose: looking one up would ask a
     * DNS server, which tells it that this phone is looking for the laptop.
     */
    fun parseLiteral(text: String): InetAddress? {
        val trimmed = text.trim().removePrefix("[").removeSuffix("]")
        val v4 = ipv4.matchEntire(trimmed)
        val valid =
            if (v4 != null) {
                v4.groupValues.drop(1).all { it.toInt() in 0..MAX_OCTET }
            } else {
                trimmed.contains(':') && ipv6.matches(trimmed)
            }
        if (!valid) return null
        return runCatching { InetAddress.getByName(trimmed) }.getOrNull()?.takeIf(::usable)
    }

    /** The addresses the user typed, then the last address each paired laptop was seen at. No repeats. */
    fun plan(
        typed: Collection<String>,
        lastSeen: Collection<String?>,
    ): List<InetAddress> = (typed + lastSeen.filterNotNull()).mapNotNull(::parseLiteral).distinct()

    private fun usable(address: InetAddress): Boolean =
        !address.isLoopbackAddress && !address.isAnyLocalAddress && !address.isMulticastAddress

    private const val MAX_OCTET = 255
}

/** How long to wait between tries: short at first, then longer, so a laptop that is off does not drain the battery. */
class ReachBackoff(
    private val stepsMs: List<Long> = listOf(5_000L, 15_000L, 45_000L, 120_000L, 300_000L),
) {
    private var index = 0

    /** The wait before the next try. The last step repeats. */
    @Synchronized
    fun next(): Long = stepsMs[index.coerceAtMost(stepsMs.lastIndex)].also { index++ }

    @Synchronized
    fun reset() {
        index = 0
    }
}
