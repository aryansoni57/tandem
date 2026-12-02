// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.autosend

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The buttons of the "new pictures" notice. */
@AndroidEntryPoint
class AutoSendReceiver : BroadcastReceiver() {
    @Inject lateinit var watcher: AutoSendWatcher

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            ACTION_SEND -> {
                val pending = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        watcher.sendWaiting()
                    } finally {
                        pending.finish()
                    }
                }
            }
            ACTION_DISMISS -> watcher.dismissWaiting()
        }
    }

    companion object {
        const val ACTION_SEND = "app.tandem.action.AUTOSEND_SEND"
        const val ACTION_DISMISS = "app.tandem.action.AUTOSEND_DISMISS"
    }
}
