// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.otp

import app.tandem.core.device.PeerSender
import app.tandem.protocol.body.ClipboardBody
import app.tandem.protocol.otp.OtpExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicReference

/** What the user chose for one-time codes. Everything is off until the user turns relaying on. */
data class OtpConfig(
    val enabled: Boolean = false,
    /** Relay codes from received texts. */
    val sms: Boolean = true,
    /** Package names whose notifications are scanned. Empty means no app. */
    val apps: Set<String> = emptySet(),
    /** Device ids that get the code. Empty means every connected, paired device. */
    val targets: Set<String> = emptySet(),
    /** Clear the laptop clipboard a minute after sending, when it still holds the code. */
    val autoClear: Boolean = false,
)

fun interface OtpConfigSource {
    suspend fun current(): OtpConfig
}

/** Tells the user that a code went out. The text must not contain the code. */
fun interface OtpNotifier {
    fun sent(deviceIds: List<String>)
}

/**
 * Finds one-time codes in texts and notifications and puts them on the laptop clipboard.
 *
 * The code goes out as a bare `kdeconnect.clipboard` packet. It is never given to the clipboard
 * store or the history, so it is not resent when a link opens and it is not kept on the phone.
 */
class OtpRelay(
    private val config: OtpConfigSource,
    private val peers: PeerSender,
    private val connectedDevices: () -> List<String>,
    private val notifier: OtpNotifier,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val clearDelayMs: Long = CLEAR_DELAY_MS,
) {
    private class Sent(val code: String, val devices: List<String>, val at: Long)

    private val last = AtomicReference<Sent?>(null)

    /** A text arrived. Returns true when a code was sent. */
    suspend fun onSms(text: String): Boolean {
        val settings = config.current()
        if (!settings.enabled || !settings.sms) return false
        return relay(text, settings)
    }

    /** A notification was posted. Returns true when a code was sent. */
    suspend fun onNotification(
        packageName: String,
        title: String,
        text: String,
    ): Boolean {
        val settings = config.current()
        if (!settings.enabled || packageName !in settings.apps) return false
        return relay("$title\n$text", settings)
    }

    /** Clears the laptop clipboard if our code is still the last thing we sent. True when a clear went out. */
    suspend fun undo(): Boolean {
        val sent = last.getAndSet(null) ?: return false
        return clear(sent)
    }

    private suspend fun relay(
        text: String,
        settings: OtpConfig,
    ): Boolean {
        val code = OtpExtractor.extract(text)?.code ?: return false
        val previous = last.get()
        // The same text often arrives twice, as a text and as a notification.
        if (previous != null && previous.code == code && now() - previous.at < DUPLICATE_WINDOW_MS) return false

        val targets = connectedDevices().filter { settings.targets.isEmpty() || it in settings.targets }
        val at = now()
        val accepted = targets.filter { peers.sendPacket(it, ClipboardBody(code).toPacket(at)) }
        if (accepted.isEmpty()) return false

        val sent = Sent(code, accepted, at)
        last.set(sent)
        notifier.sent(accepted)
        if (settings.autoClear) {
            scope.launch {
                delay(clearDelayMs)
                if (last.compareAndSet(sent, null)) clear(sent)
            }
        }
        return true
    }

    private suspend fun clear(sent: Sent): Boolean =
        sent.devices.map { peers.sendPacket(it, ClipboardBody("").toPacket()) }.any { it }

    companion object {
        const val CLEAR_DELAY_MS = 60_000L
        const val DUPLICATE_WINDOW_MS = 30_000L
    }
}
