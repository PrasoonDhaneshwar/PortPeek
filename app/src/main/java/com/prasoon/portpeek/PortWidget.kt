package com.prasoon.portpeek

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.prasoon.portpeek.data.PortRepository
import com.prasoon.portpeek.widget.WatchJob
import com.prasoon.portpeek.widget.WidgetViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the widget's events. [WidgetViews] draws it.
 *
 * Don't rename or move this class or [MainActivity]: Android knows placed widgets and home screen icons
 * by their full class name, so an update would remove them.
 */
class PortWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> inBackground(context) { refreshIfIdle(showForMs = 700) }
            ACTION_TOGGLE -> inBackground(context) {
                toggle()
                refreshIfIdle()
            }
            else -> super.onReceive(context, intent)
        }
    }

    // Also called after a reboot, which cancels the watch job, and an app update, which can outdate it
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        inBackground(context) {
            update()
            refreshIfIdle()
        }
    }

    override fun onDisabled(context: Context) = WatchJob.stop(context)

    private fun inBackground(context: Context, action: suspend PortRepository.() -> Unit) {
        WatchJob.start(context)
        val pending = goAsync()
        scope.launch {
            try {
                Dependencies.portRepository(context).action()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.prasoon.portpeek.REFRESH"
        const val ACTION_TOGGLE = "com.prasoon.portpeek.TOGGLE"

        /** Not tied to a receiver, because each one only lives for a single broadcast. */
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }
}
