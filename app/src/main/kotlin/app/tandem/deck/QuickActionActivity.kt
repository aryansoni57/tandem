// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.deck

import android.os.Bundle
import androidx.activity.ComponentActivity
import app.tandem.core.service.ConnectionService

/**
 * Entry for app shortcuts. It hands the quick action to the connection service and finishes, with no
 * screen of its own.
 */
class QuickActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra(EXTRA_ID)
        if (id != null) ConnectionService.runQuickAction(this, id, intent.getStringExtra(EXTRA_ARG))
        finish()
    }

    companion object {
        const val ACTION = "app.tandem.action.QUICK_ACTION"
        const val EXTRA_ID = "app.tandem.extra.QUICK_ID"
        const val EXTRA_ARG = "app.tandem.extra.QUICK_ARG"
    }
}
