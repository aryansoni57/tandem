// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.pairing

import app.tandem.core.trust.GuestTerms
import javax.inject.Inject
import javax.inject.Singleton

/** Terms picked in the pairing sheet, kept until the pairing starts. One use only: taking them clears them. */
@Singleton
class GuestTermsDraft
    @Inject
    constructor() {
        @Volatile var terms: GuestTerms? = null

        fun take(): GuestTerms? = terms.also { terms = null }
    }

/** Plain names for plugin ids in the guest screens. An id that is not listed is shown as it is. */
object PluginLabels {
    private val names =
        mapOf(
            "ping" to "Ping",
            "battery" to "Battery",
            "clipboard" to "Clipboard",
            "share" to "Files and links",
            "notifications" to "Notifications",
            "mousepad" to "Remote input",
            "mpris" to "Media control",
            "presenter" to "Presenter",
            "runcommand" to "Run commands",
            "findmyphone" to "Find my phone",
            "telephony" to "Call alerts",
            "sms" to "Texts",
            "sftp" to "Phone files (SFTP)",
            "lockdevice" to "Lock laptop",
            "systemvolume" to "Laptop volume",
        )

    fun of(id: String): String = names[id] ?: id
}
