package com.prasoon.portpeek.data

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow

class FakePhone(
    override var wirelessDebugging: Boolean? = true,
    override var developerOptions: Boolean = true,
    override var wifiIp: String? = "192.168.1.20",
    override var canToggle: Boolean = false,
) : Phone {
    override val changes = MutableSharedFlow<Unit>()

    override fun setWirelessDebugging(on: Boolean) {
        wirelessDebugging = on
    }
}

/** Takes a second to search, or never finishes if [hangs]. */
class FakeFinder(var port: Int? = 39341, var hangs: Boolean = false) : PortFinder {
    var searches = 0

    override suspend fun isAdb(port: Int) = port == this.port

    override suspend fun find(timeoutMs: Long): Int? {
        searches++
        if (hangs) awaitCancellation()
        delay(1_000)
        return port
    }
}

class FakeStore(override var endpoint: Endpoint? = null) : EndpointStore
