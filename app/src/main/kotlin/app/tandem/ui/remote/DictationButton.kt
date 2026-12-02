// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.remote

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.tandem.R

/** A microphone button: speak, and the text is typed on the laptop. [onText] gets the final text. */
@Composable
fun DictationButton(onText: (String) -> Unit) {
    val context = LocalContext.current
    val latest by rememberUpdatedState(onText)
    var state by remember { mutableStateOf<DictationState>(DictationState.Idle) }
    val dictation =
        remember { SpeechDictation(context, onText = { latest(it) }, onState = { state = it }) }
    DisposableEffect(dictation) { onDispose { dictation.destroy() } }

    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) dictation.start() else state = DictationState.Failed(DictationState.Reason.Other)
        }

    Column {
        val listening = state is DictationState.Listening
        FilledTonalButton(
            onClick = {
                if (listening) {
                    dictation.stop()
                    state = DictationState.Idle
                } else if (
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    dictation.start()
                } else {
                    ask.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        ) {
            Text(stringResource(if (listening) R.string.dictate_stop else R.string.dictate_start))
        }
        val line =
            when (val current = state) {
                DictationState.Idle -> null
                is DictationState.Listening ->
                    current.partial.ifEmpty {
                        stringResource(
                            if (current.onDevice) R.string.dictate_on_device else R.string.dictate_service,
                        )
                    }
                is DictationState.Failed ->
                    stringResource(
                        when (current.reason) {
                            DictationState.Reason.Unavailable -> R.string.dictate_unavailable
                            DictationState.Reason.NoSpeech -> R.string.dictate_no_speech
                            DictationState.Reason.Network -> R.string.dictate_network
                            DictationState.Reason.Other -> R.string.dictate_error
                        },
                    )
            }
        if (line != null) {
            Text(
                line,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
