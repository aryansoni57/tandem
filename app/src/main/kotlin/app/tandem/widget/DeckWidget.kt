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
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tandem.MainActivity
import app.tandem.core.service.ConnectionService
import app.tandem.plugins.macro.Macro
import app.tandem.plugins.macro.MacroModule
import kotlinx.coroutines.flow.first

/** Home-screen buttons for the first macros of the deck. A tap runs the macro through the connection service. */
class DeckWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val macros = WidgetEntryPoint.from(context).macroStore().macros.first().take(MAX_BUTTONS)
        provideContent { GlanceTheme { DeckContent(context, macros) } }
    }

    @Composable
    private fun DeckContent(
        context: Context,
        macros: List<Macro>,
    ) {
        Column(
            modifier =
                GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).padding(8.dp),
        ) {
            if (macros.isEmpty()) {
                Text(
                    context.getString(app.tandem.R.string.widget_deck_empty),
                    style = TextStyle(color = GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
                )
            }
            macros.chunked(PER_ROW).forEach { row ->
                Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    row.forEach { macro ->
                        Column(
                            modifier =
                                GlanceModifier.defaultWeight().padding(2.dp).size(width = 80.dp, height = 48.dp)
                                    .background(GlanceTheme.colors.primaryContainer)
                                    .clickable(
                                        actionStartService(
                                            ConnectionService.quickActionIntent(
                                                context,
                                                MacroModule.MACRO_ACTION,
                                                macro.id.toString(),
                                            ),
                                            isForegroundService = true,
                                        ),
                                    ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                macro.label,
                                maxLines = 2,
                                style =
                                    TextStyle(
                                        color = GlanceTheme.colors.onPrimaryContainer,
                                        fontWeight = FontWeight.Medium,
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val MAX_BUTTONS = 6
        const val PER_ROW = 3
    }
}

class DeckWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DeckWidget()
}
