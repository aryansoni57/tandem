// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.autosend

/** A picture the media store knows about. [dateAddedSec] is when it was added, in seconds. */
data class Candidate(
    val uri: String,
    val name: String,
    val relativePath: String?,
    val dateAddedSec: Long,
    val size: Long,
)

enum class AutoFolder { CAMERA, SCREENSHOTS }

enum class AutoMode {
    /** Send as soon as a new picture appears. */
    AUTOMATIC,

    /** Show a notice with a "Send to laptop" button. */
    ASK,
}

/** What the user chose. Nothing is sent until [enabled] is on and a folder is chosen. */
data class AutoSendConfig(
    val enabled: Boolean = false,
    val folders: Set<AutoFolder> = emptySet(),
    val mode: AutoMode = AutoMode.ASK,
    /** Send only on this Wi-Fi. Null means any network. */
    val onlyOnSsid: String? = null,
    val onlyWhileCharging: Boolean = false,
    /** The laptop to send to. Null means the first connected one. */
    val deviceId: String? = null,
)

/** The phone state the gates look at. */
data class AutoSendState(
    val ssid: String?,
    val charging: Boolean,
    val connectedDevices: List<String>,
)

object AutoSendRules {
    /** A picture older than this when it is found is left alone: it is not "new" any more. */
    const val MAX_AGE_SEC = 24 * 60 * 60L

    /** At most this many pictures go in one scan, so a burst cannot flood the link. */
    const val MAX_PER_SCAN = 20

    fun folderOf(relativePath: String?): AutoFolder? {
        val path = relativePath?.lowercase()?.trim('/') ?: return null
        return when {
            path.contains("screenshot") -> AutoFolder.SCREENSHOTS
            path.startsWith("dcim/camera") -> AutoFolder.CAMERA
            else -> null
        }
    }

    /** The laptop to send to, or null when the gates are closed. */
    fun target(
        config: AutoSendConfig,
        state: AutoSendState,
    ): String? {
        if (!config.enabled || config.folders.isEmpty()) return null
        if (config.onlyWhileCharging && !state.charging) return null
        if (config.onlyOnSsid != null && config.onlyOnSsid != state.ssid) return null
        return config.deviceId?.takeIf { it in state.connectedDevices }
            ?: state.connectedDevices.firstOrNull().takeIf { config.deviceId == null }
    }

    /**
     * The pictures to send: in a chosen folder, added after [sinceSec], not too old, not sent before, oldest
     * first, at most [MAX_PER_SCAN].
     */
    fun select(
        candidates: List<Candidate>,
        config: AutoSendConfig,
        sinceSec: Long,
        nowSec: Long,
        alreadySent: (Candidate) -> Boolean,
    ): List<Candidate> =
        candidates
            .filter { it.dateAddedSec > sinceSec && nowSec - it.dateAddedSec <= MAX_AGE_SEC }
            .filter { folderOf(it.relativePath) in config.folders }
            .filterNot(alreadySent)
            .sortedBy { it.dateAddedSec }
            .take(MAX_PER_SCAN)
}
