package com.prasoon.portpeek

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import kotlin.concurrent.thread

class PortWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> inBackground(context) {}
            ACTION_TOGGLE -> inBackground(context) {
                if (AdbWifi.canToggle(context)) {
                    AdbWifi.setEnabled(context, AdbWifi.isEnabled(context) != true)
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    // Also called after a reboot or app update, both of which cancel the watch job
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        draw(context)
        inBackground(context) {}
    }

    override fun onDisabled(context: Context) = WatchJob.stop(context)

    private fun inBackground(context: Context, before: () -> Unit) {
        WatchJob.start(context)
        val pending = goAsync()
        thread {
            try {
                before()
                PortState.refreshIfIdle(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val ACTION_REFRESH = "com.prasoon.portpeek.REFRESH"
        private const val ACTION_TOGGLE = "com.prasoon.portpeek.TOGGLE"

        fun draw(context: Context, searching: Boolean = false) {
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                RemoteViews(
                    mapOf(
                        SizeF(100f, 40f) to build(context, searching, compact = true),
                        SizeF(230f, 40f) to build(context, searching, compact = false),
                    )
                )
            } else {
                build(context, searching, compact = false)
            }
            AppWidgetManager.getInstance(context)
                .updateAppWidget(ComponentName(context, PortWidget::class.java), views)
        }

        private fun build(context: Context, searching: Boolean, compact: Boolean): RemoteViews {
            val (small, big) = PortState.text(context, searching)
            val on = AdbWifi.isEnabled(context) == true
            val app = activity(context, Intent(context, MainActivity::class.java))
            // Until Developer options is on, no button has anything to act on, so they open the guide
            val locked = Setup.next(context) == SetupStep.DEVELOPER_OPTIONS
            return RemoteViews(context.packageName, R.layout.widget).apply {
                setTextViewText(R.id.small, small)
                setTextViewText(R.id.big, big)
                setInt(
                    R.id.power, "setColorFilter",
                    context.getColor(if (on) R.color.widget_accent else R.color.widget_text_dim)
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
                setOnClickPendingIntent(R.id.refresh, broadcast(context, ACTION_REFRESH))
                setOnClickPendingIntent(
                    R.id.power,
                    // Without the permission, the app explains how to grant it
                    if (!locked && AdbWifi.canToggle(context)) broadcast(context, ACTION_TOGGLE) else app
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
}
