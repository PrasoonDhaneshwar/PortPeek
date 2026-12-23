package com.prasoon.portpeek.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PortRepositoryTest {
    private val known = Endpoint("192.168.1.20", 39341)
    private val phone = FakePhone()
    private val finder = FakeFinder()
    private val store = FakeStore()
    private val drawn = mutableListOf<PortState>()
    private val repository by lazy { PortRepository(phone, finder, store) { drawn += it } }

    @Test
    fun `finds and saves the port`() = runTest {
        repository.refresh()
        assertEquals(known, repository.state.value.endpoint)
        assertEquals(known, store.endpoint)
        assertEquals(listOf(true, false), drawn.map { it.searching })
    }

    @Test
    fun `a port that still works is kept without searching or flickering`() = runTest {
        store.endpoint = known
        repository.refresh()
        assertEquals(0, finder.searches)
        assertEquals(listOf(false), drawn.map { it.searching })
    }

    @Test
    fun `after a tap, searching is visible even when the port is known`() = runTest {
        store.endpoint = known
        repository.refreshIfIdle(showForMs = 700)
        assertEquals(700, currentTime)
        assertEquals(listOf(true, false), drawn.map { it.searching })
        assertEquals(known, repository.state.value.endpoint)
    }

    @Test
    fun `an old port is replaced, and not shown while searching`() = runTest {
        store.endpoint = Endpoint("192.168.1.20", 31000)
        repository.refresh()
        assertNull(drawn.first().endpoint)
        assertEquals(known, repository.state.value.endpoint)
    }

    @Test
    fun `a new Wi-Fi network changes the address`() = runTest {
        store.endpoint = known
        phone.wifiIp = "10.0.0.7"
        repository.refresh()
        assertEquals(Endpoint("10.0.0.7", 39341), repository.state.value.endpoint)
    }

    @Test
    fun `forgets the port when switched off`() = runTest {
        store.endpoint = known
        phone.wirelessDebugging = false
        repository.refresh()
        assertNull(store.endpoint)
        assertEquals(0, finder.searches)
    }

    @Test
    fun `a cancelled search doesn't stay on Finding`() = runTest {
        finder.hangs = true
        val search = launch { repository.refresh() }
        runCurrent()
        assertTrue(repository.state.value.searching)
        search.cancelAndJoin()
        assertFalse(repository.state.value.searching)
    }

    @Test
    fun `refreshIfIdle leaves a running search alone`() = runTest {
        launch { repository.refresh() }
        advanceTimeBy(500)
        repository.refreshIfIdle(showForMs = 700)
        assertEquals(500, currentTime)
        assertEquals(1, finder.searches)
    }

    @Test
    fun `toggle needs the permission`() {
        repository.toggle()
        assertEquals(true, phone.wirelessDebugging)
        phone.canToggle = true
        repository.toggle()
        assertEquals(false, phone.wirelessDebugging)
    }
}
