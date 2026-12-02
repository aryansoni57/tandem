// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.remote

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Splits dictated text into pieces small enough for one key packet each, at word boundaries. */
object TextChunks {
    const val DEFAULT_MAX = 120

    /** The pieces joined together give [text] back. A word longer than [max] is cut. */
    fun split(
        text: String,
        max: Int = DEFAULT_MAX,
    ): List<String> {
        require(max > 0)
        val out = mutableListOf<String>()
        val current = StringBuilder()
        // A token is a word with the spaces after it, so no space is lost between pieces.
        Regex("""\S+\s*|\s+""").findAll(text).forEach { match ->
            var token = match.value
            while (token.length > max) {
                if (current.isNotEmpty()) {
                    out += current.toString()
                    current.clear()
                }
                out += token.take(max)
                token = token.drop(max)
            }
            if (current.length + token.length > max) {
                out += current.toString()
                current.clear()
            }
            current.append(token)
        }
        if (current.isNotEmpty()) out += current.toString()
        return out
    }
}

/** What the microphone button shows. */
sealed interface DictationState {
    data object Idle : DictationState

    /** [onDevice] is true when recognition runs on the phone and no audio leaves it. */
    data class Listening(val onDevice: Boolean, val partial: String = "") : DictationState

    data class Failed(val reason: Reason) : DictationState

    enum class Reason { Unavailable, NoSpeech, Network, Other }
}

/**
 * Speech to text through the system recognizer. It prefers an on-device recognizer, and says when it
 * had to fall back to the phone's speech service, which may send audio to its provider.
 * Create it and call every method on the main thread.
 */
class SpeechDictation(
    private val context: Context,
    private val onText: (String) -> Unit,
    private val onState: (DictationState) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null
    private var onDevice = false

    fun start() {
        stop()
        val device =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        if (!device && !SpeechRecognizer.isRecognitionAvailable(context)) {
            onState(DictationState.Failed(DictationState.Reason.Unavailable))
            return
        }
        onDevice = device
        val created =
            if (device && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        created.setRecognitionListener(listener)
        created.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
        )
        recognizer = created
        onState(DictationState.Listening(onDevice))
    }

    /** Stops listening and keeps what was heard so far. */
    fun stop() {
        recognizer?.run {
            stopListening()
            destroy()
        }
        recognizer = null
    }

    fun destroy() {
        recognizer?.destroy()
        recognizer = null
    }

    private val listener =
        object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onText(text)
                onState(DictationState.Idle)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text =
                    partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                onState(DictationState.Listening(onDevice, text))
            }

            override fun onError(error: Int) {
                val reason =
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            DictationState.Reason.NoSpeech
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            DictationState.Reason.Network
                        else -> DictationState.Reason.Other
                    }
                onState(DictationState.Failed(reason))
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }
}
