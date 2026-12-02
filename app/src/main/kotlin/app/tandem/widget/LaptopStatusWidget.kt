// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tandem.MainActivity
import app.tandem.R
import app.tandem.plugins.status.LaptopStatus
import kotlinx.coroutines.flow.first

/** Laptop battery, lock state and what is playing, as the laptop last reported them. */
class LaptopStatusWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val status = WidgetEntryPoint.from(context).laptopStatus().status.first()
        provideContent { GlanceTheme { StatusContent(context, status) } }
    }

    @Composable
    private fun StatusContent(
        context: Context,
        status: LaptopStatus?,
    ) {
        val text = TextStyle(color = GlanceTheme.colors.onSurface)
        Column(
            modifier =
                GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).padding(12.dp)
                    .clickable(actionStartActivity<MainActivity>()),
        ) {
            if (status == null) {
                Text(context.getString(R.string.widget_status_none), style = text)
                return@Column
            }
            Text(status.name, style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold))
            if (!status.connected) {
                Text(context.getString(R.string.widget_status_away), style = text)
                return@Column
            }
            status.batteryPercent?.let {
                val charging = if (status.charging == true) context.getString(R.string.widget_status_charging) else ""
                Text("$it%$charging", style = text)
            }
            status.locked?.let {
                Text(
                    context.getString(if (it) R.string.widget_status_locked else R.string.widget_status_unlocked),
                    style = text,
                )
            }
            status.nowPlaying?.let { Text(it, maxLines = 2, style = text) }
        }
    }
}

class LaptopStatusWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LaptopStatusWidget()
}
