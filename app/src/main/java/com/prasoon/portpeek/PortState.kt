package com.prasoon.portpeek

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** The last known state, kept so the widget can be redrawn at any time without searching again. */
object PortState {
    private val lock = ReentrantLock()

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("state", Context.MODE_PRIVATE)

    fun endpoint(context: Context): Endpoint? {
        val port = prefs(context).getInt("port", 0)
        val ip = prefs(context).getString("ip", null)
        return if (port != 0 && ip != null) Endpoint(ip, port) else null
    }

    /** Like [refresh], but does nothing if a search is already running. For broadcasts, which must be quick. */
    fun refreshIfIdle(context: Context) {
        if (!lock.tryLock()) return
        try {
            refresh(context)
        } finally {
            lock.unlock()
        }
    }

    /** Searches for the port, saves the result and redraws every widget. Blocks. */
    fun refresh(context: Context, timeoutMs: Long = 6_000) = lock.withLock {
        PortWidget.draw(context, searching = true)
        val endpoint =
            if (AdbWifi.isEnabled(context) == false) null
            else AdbWifi.findEndpoint(endpoint(context)?.port, timeoutMs)
        prefs(context).edit().apply {
            if (endpoint == null) clear() else putInt("port", endpoint.port).putString("ip", endpoint.ip)
        }.apply()
        PortWidget.draw(context)
    }

    /** What to show: a small line and a big line. */
    fun text(context: Context, searching: Boolean): Pair<String, String> {
        val endpoint = endpoint(context)
        val title = context.getString(R.string.title)
        val step = Setup.next(context)
        return when {
            step == SetupStep.DEVELOPER_OPTIONS -> title to context.getString(R.string.set_up)
            AdbWifi.isEnabled(context) == false -> title to context.getString(R.string.off)
            searching -> title to context.getString(R.string.searching)
            endpoint != null -> endpoint.ip to endpoint.port.toString()
            step == SetupStep.WIFI -> title to context.getString(R.string.no_wifi)
            else -> title to context.getString(R.string.not_found)
        }
    }
}
