package com.prasoon.portpeek.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.LayoutRes
import com.prasoon.portpeek.MainActivity
import com.prasoon.portpeek.PortWidget
import com.prasoon.portpeek.R
import com.prasoon.portpeek.data.PortState
import com.prasoon.portpeek.data.SetupStep
import com.prasoon.portpeek.ui.OpenSettingsActivity

/** Draws the widget. */
object WidgetViews {
    fun draw(context: Context, state: PortState) {
        val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android picks the closest size that fits. Each needs its own RemoteViews: a shared one only
            // keeps the last size it was given
            RemoteViews(
                mapOf(
                    SizeF(100f, 40f) to build(context, state, R.layout.widget_narrow),
                    SizeF(190f, 40f) to build(context, state),
                    SizeF(100f, 120f) to build(context, state, R.layout.widget_large),
                    SizeF(190f, 120f) to build(context, state, R.layout.widget_large),
                )
            )
        } else {
            build(context, state)
        }
        AppWidgetManager.getInstance(context)
            .updateAppWidget(ComponentName(context, PortWidget::class.java), views)
    }

    private fun build(
        context: Context,
        state: PortState,
        @LayoutRes layout: Int = R.layout.widget,
    ): RemoteViews {
        val app = activity(context, Intent(context, MainActivity::class.java))
        // Until Developer options is on, there's no Wireless debugging screen, so open the guide
        val locked = state.step == SetupStep.DEVELOPER_OPTIONS
        return RemoteViews(context.packageName, layout).apply {
            setTextViewText(R.id.small, state.smallText(context))
            setTextViewText(R.id.big, state.bigText(context))

            // Not the whole background: HyperOS then hides the buttons inside it from screen readers
            val text = if (layout == R.layout.widget) listOf(R.id.info) else listOf(R.id.small, R.id.big)
            text.forEach { setOnClickPendingIntent(it, app) }
            setOnClickPendingIntent(
                R.id.wireless, if (locked) app else open(context, OpenSettingsActivity.WIRELESS)
            )
            setOnClickPendingIntent(R.id.refresh, broadcast(context, PortWidget.ACTION_REFRESH))
        }
    }

    private fun open(context: Context, screen: String) =
        activity(context, Intent(context, OpenSettingsActivity::class.java).setAction(screen))

    private fun activity(context: Context, intent: Intent) = PendingIntent.getActivity(
        context, 0, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE
    )

    private fun broadcast(context: Context, action: String) = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, PortWidget::class.java).setAction(action)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_IMMUTABLE
    )
}
