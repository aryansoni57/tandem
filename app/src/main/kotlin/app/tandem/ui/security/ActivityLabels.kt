// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.security

/** Plain-language lines for the activity log. Only packet types are known here, never contents. */
object ActivityLabels {
    private val labels =
        mapOf(
            ("kdeconnect.share.request" to false) to "Received a file, link or text",
            ("kdeconnect.share.request" to true) to "Sent a file, link or text",
            ("kdeconnect.clipboard" to false) to "Received clipboard text",
            ("kdeconnect.clipboard" to true) to "Sent clipboard text",
            ("kdeconnect.clipboard.connect" to true) to "Synced the clipboard on connect",
            ("kdeconnect.clipboard.file" to false) to "Received a file through the clipboard",
            ("kdeconnect.runcommand" to false) to "Received the command list",
            ("kdeconnect.runcommand.request" to true) to "Asked the laptop to run a command",
            ("kdeconnect.runcommand.output" to false) to "Received command output",
            ("kdeconnect.findmyphone.request" to false) to "Laptop rang this phone",
            ("kdeconnect.ping" to false) to "Received a ping",
            ("kdeconnect.ping" to true) to "Sent a ping",
            ("kdeconnect.sftp.request" to false) to "Laptop asked to browse this phone's files",
            ("kdeconnect.sftp" to true) to "Offered this phone's files over SFTP",
            ("kdeconnect.sms.request" to false) to "Laptop sent a text through this phone",
            ("kdeconnect.sms.request_conversations" to false) to "Laptop read the conversation list",
            ("kdeconnect.sms.request_conversation" to false) to "Laptop read a conversation",
            ("kdeconnect.sms.messages" to true) to "Sent texts to the laptop",
            ("kdeconnect.notification" to true) to "Sent a notification",
            ("kdeconnect.notification.request" to false) to "Laptop requested notifications",
            ("kdeconnect.notification.reply" to false) to "Laptop replied to a notification",
            ("kdeconnect.notification.action" to false) to "Laptop used a notification action",
            ("kdeconnect.telephony" to true) to "Sent a call alert",
            ("kdeconnect.lock.request" to true) to "Asked the laptop to lock or report its lock state",
            ("kdeconnect.lock" to false) to "Received the laptop's lock state",
            ("kdeconnect.systemvolume.request" to true) to "Changed the laptop's volume",
        )

    fun describe(
        packetType: String,
        outgoing: Boolean,
    ): String =
        labels[packetType to outgoing]
            ?: "${if (outgoing) "Sent" else "Received"} ${packetType.removePrefix("kdeconnect.")}"
}
