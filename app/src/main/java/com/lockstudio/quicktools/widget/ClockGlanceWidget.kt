package com.lockstudio.quicktools.widget

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.lockstudio.quicktools.MainActivity
import com.lockstudio.quicktools.R
import com.lockstudio.quicktools.data.ClockColorOption
import com.lockstudio.quicktools.data.ClockFontStyle
import com.lockstudio.quicktools.data.QuickToolsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ClockGlanceWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = QuickToolsRepository(context)
        val initialPrefs = repository.preferencesFlow.first()

        provideContent {
            val prefs = currentState<Preferences>()
            val colorId = prefs[KEY_COLOR_ID] ?: initialPrefs.clockColorId
            val styleId = prefs[KEY_STYLE_ID] ?: initialPrefs.clockStyleId
            val use24H = prefs[KEY_USE_24H] ?: initialPrefs.use24HourFormat

            ClockWidgetContent(
                context = context,
                colorId = colorId,
                styleId = styleId,
                use24H = use24H
            )
        }
    }

    @Composable
    private fun ClockWidgetContent(
        context: Context,
        colorId: String,
        styleId: String,
        use24H: Boolean
    ) {
        val colorOption = ClockColorOption.entries.firstOrNull { it.id == colorId }
            ?: ClockColorOption.PURE_WHITE
        val styleOption = ClockFontStyle.entries.firstOrNull { it.id == styleId }
            ?: ClockFontStyle.MONO

        val layoutRes = when (styleOption) {
            ClockFontStyle.MONO -> R.layout.widget_clock_text
            ClockFontStyle.SANS -> R.layout.widget_clock_text_sans
            ClockFontStyle.SERIF -> R.layout.widget_clock_text_serif
        }

        val remoteViews = RemoteViews(context.packageName, layoutRes).apply {
            setTextColor(R.id.widget_text_clock, colorOption.argb)
            setTextColor(R.id.widget_text_date, (colorOption.argb and 0x00FFFFFF) or (0xCC shl 24))

            if (use24H) {
                setCharSequence(R.id.widget_text_clock, "setFormat24Hour", "HH:mm:ss")
                setCharSequence(R.id.widget_text_clock, "setFormat12Hour", "HH:mm:ss")
            } else {
                setCharSequence(R.id.widget_text_clock, "setFormat24Hour", "hh:mm:ss a")
                setCharSequence(R.id.widget_text_clock, "setFormat12Hour", "hh:mm:ss a")
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                setString(R.id.widget_text_clock, "setFontFeatureSettings", "tnum")
            }
        }

        Box(
            modifier = GlanceModifier
                .fillMaxSize()
                .cornerRadius(24.dp)
                .background(Color(0x660F172A))
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            AndroidRemoteViews(remoteViews = remoteViews)
        }
    }

    companion object {
        val KEY_COLOR_ID = stringPreferencesKey("widget_clock_color_id")
        val KEY_STYLE_ID = stringPreferencesKey("widget_clock_style_id")
        val KEY_USE_24H = booleanPreferencesKey("widget_use_24h")

        suspend fun pushUpdate(
            context: Context,
            colorId: String,
            styleId: String,
            use24H: Boolean
        ) {
            val manager = GlanceAppWidgetManager(context)
            val glanceIds = manager.getGlanceIds(ClockGlanceWidget::class.java)
            glanceIds.forEach { glanceId ->
                androidx.glance.appwidget.state.updateAppWidgetState(
                    context = context,
                    definition = PreferencesGlanceStateDefinition,
                    glanceId = glanceId
                ) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[KEY_COLOR_ID] = colorId
                        this[KEY_STYLE_ID] = styleId
                        this[KEY_USE_24H] = use24H
                    }
                }
                ClockGlanceWidget().update(context, glanceId)
            }
        }
    }
}

class ClockGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ClockGlanceWidget()

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == Intent.ACTION_USER_PRESENT ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = QuickToolsRepository(context).preferencesFlow.first()
                    ClockGlanceWidget.pushUpdate(
                        context = context,
                        colorId = prefs.clockColorId,
                        styleId = prefs.clockStyleId,
                        use24H = prefs.use24HourFormat
                    )
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
