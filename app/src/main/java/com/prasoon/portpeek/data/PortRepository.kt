package com.prasoon.portpeek.data

import android.content.SharedPreferences
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps the last known port, so there's something to show and to try first next time. */
interface EndpointStore {
    var endpoint: Endpoint?
}

/**
 * The one place that knows the current state and looks for the port. The app, the widget and
 * WatchJob all share one instance.
 *
 * @param onState Called with every new state, before the call that caused it returns. Draws the widget.
 */
class PortRepository(
    private val phone: Phone,
    private val finder: PortFinder,
    private val store: EndpointStore,
    private val onState: (PortState) -> Unit,
) {
    private val searching = Mutex()
    private val _state = MutableStateFlow(PortState.of(phone, store.endpoint, searching = false))

    val state: StateFlow<PortState> = _state.asStateFlow()

    /** See [Phone.changes]. */
    val changes: Flow<Unit> get() = phone.changes

    /** Looks at the phone's settings again, without searching for the port. */
    fun update() = publish(_state.value.searching)

    fun toggle() {
        if (phone.canToggle) phone.setWirelessDebugging(phone.wirelessDebugging != true)
    }

    /**
     * Finds the port, waiting for any search that's already running.
     *
     * Checking the last known port is so quick that nothing visibly happens. After a tap, pass
     * [showForMs] to show "Finding…" for at least that long, or the button looks broken.
     */
    suspend fun refresh(timeoutMs: Long = 6_000, showForMs: Long = 0) =
        searching.withLock { search(timeoutMs, showForMs) }

    /** Like [refresh], but does nothing if a search is running. For broadcasts, which must be quick. */
    suspend fun refreshIfIdle(showForMs: Long = 0) {
        if (!searching.tryLock()) return
        try {
            search(timeoutMs = 6_000, showForMs)
        } finally {
            searching.unlock()
        }
    }

    private suspend fun search(timeoutMs: Long, showForMs: Long) {
        try {
            if (phone.wirelessDebugging == false || phone.wifiIp == null) {
                store.endpoint = null
                return
            }
            if (showForMs > 0) publish(searching = true)
            coroutineScope {
                val port = async { findPort(timeoutMs) }
                delay(showForMs)
                val ip = phone.wifiIp
                store.endpoint = port.await()?.let { if (ip != null) Endpoint(ip, it) else null }
            }
        } finally { // Also when cancelled, so nothing is left saying "Finding…"
            publish(searching = false)
        }
    }

    private suspend fun findPort(timeoutMs: Long): Int? {
        val last = store.endpoint?.port
        if (last != null && finder.isAdb(last)) return last
        store.endpoint = null
        publish(searching = true)
        return finder.find(timeoutMs)
    }

    @Synchronized
    private fun publish(searching: Boolean) {
        val state = PortState.of(phone, store.endpoint, searching)
        _state.value = state
        onState(state)
    }
}

class SavedEndpoint(private val prefs: SharedPreferences) : EndpointStore {
    override var endpoint: Endpoint?
        get() {
            val port = prefs.getInt("port", 0)
            val ip = prefs.getString("ip", null)
            return if (port != 0 && ip != null) Endpoint(ip, port) else null
        }
        set(value) = prefs.edit().apply {
            if (value == null) clear() else putInt("port", value.port).putString("ip", value.ip)
        }.apply()
}
