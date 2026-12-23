package com.prasoon.portpeek.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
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
            RemoteViews(
                mapOf(
                    SizeF(100f, 40f) to build(context, state, compact = true),
                    SizeF(230f, 40f) to build(context, state, compact = false),
                )
            )
        } else {
            build(context, state, compact = false)
        }
        AppWidgetManager.getInstance(context)
            .updateAppWidget(ComponentName(context, PortWidget::class.java), views)
    }

    private fun build(context: Context, state: PortState, compact: Boolean): RemoteViews {
        val app = activity(context, Intent(context, MainActivity::class.java))
        // Until Developer options is on, no button has anything to act on, so they open the guide
        val locked = state.step == SetupStep.DEVELOPER_OPTIONS
        return RemoteViews(context.packageName, R.layout.widget).apply {
            setTextViewText(R.id.small, state.smallText(context))
            setTextViewText(R.id.big, state.bigText(context))
            setInt(
                R.id.power, "setColorFilter",
                context.getColor(
                    if (state.wirelessDebugging == true) R.color.widget_accent
                    else R.color.widget_text_dim
                )
            )
            val extras = if (compact) View.GONE else View.VISIBLE
            setViewVisibility(R.id.dev, extras)
            setViewVisibility(R.id.power, extras)

            setOnClickPendingIntent(
                R.id.info, if (locked) app else open(context, OpenSettingsActivity.WIRELESS)
            )
            setOnClickPendingIntent(
                R.id.dev, if (locked) app else open(context, OpenSettingsActivity.DEVELOPER)
            )
            setOnClickPendingIntent(R.id.refresh, broadcast(context, PortWidget.ACTION_REFRESH))
            setOnClickPendingIntent(
                R.id.power,
                // Without the permission, the app explains how to grant it
                if (!locked && state.canToggle) broadcast(context, PortWidget.ACTION_TOGGLE) else app
            )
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
