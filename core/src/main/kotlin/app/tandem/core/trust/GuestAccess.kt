// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.trust

import app.tandem.core.data.TrustedDeviceEntity

/**
 * Guest and limited pairings. A pairing may expire on its own and may allow only some plugins. Both are
 * kept on the phone only: the other device still thinks it is paired until the phone tells it otherwise.
 */
object GuestAccess {
    fun isExpired(
        device: TrustedDeviceEntity,
        nowMs: Long,
    ): Boolean = device.expiresAt?.let { nowMs >= it } == true

    /** The plugin ids this device may use, or null when it may use all. An empty set allows none. */
    fun allowedPlugins(device: TrustedDeviceEntity): Set<String>? = decode(device.allowedPlugins)

    /** True when [device] may use the plugin [pluginId]. */
    fun allows(
        device: TrustedDeviceEntity,
        pluginId: String,
    ): Boolean = allowedPlugins(device)?.contains(pluginId) ?: true

    fun decode(stored: String?): Set<String>? =
        stored?.split(
            ',',
        )?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet()

    fun encode(plugins: Set<String>?): String? = plugins?.sorted()?.joinToString(",")

    /** The time a guest pairing of [durationMs] started at [nowMs] ends. */
    fun expiryFor(
        nowMs: Long,
        durationMs: Long?,
    ): Long? = durationMs?.let { nowMs + it }
}

/** What a guest may do and for how long. A null field means no limit. */
data class GuestTerms(
    val durationMs: Long? = null,
    val plugins: Set<String>? = null,
) {
    companion object {
        const val HOUR_MS = 60L * 60 * 1000
        const val DAY_MS = 24 * HOUR_MS
        const val WEEK_MS = 7 * DAY_MS
    }
}
