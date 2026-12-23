package com.prasoon.portpeek.ui

import com.prasoon.portpeek.R
import com.prasoon.portpeek.data.FakeFinder
import com.prasoon.portpeek.data.FakePhone
import com.prasoon.portpeek.data.FakeStore
import com.prasoon.portpeek.data.PortRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val phone = FakePhone(wirelessDebugging = false)
    private val finder = FakeFinder()
    private val viewModel by lazy { MainViewModel(PortRepository(phone, finder, FakeStore()) {}) }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `finds the port when wireless debugging is switched on while the app is open`() = runTest {
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(R.string.off, viewModel.state.value.status)

        phone.wirelessDebugging = true
        phone.changes.emit(Unit)
        advanceUntilIdle()
        assertEquals(39341, viewModel.state.value.endpoint?.port)
    }

    @Test
    fun `rotating during a search doesn't start another`() = runTest {
        phone.wirelessDebugging = true
        finder.port = null // A saved port would hide a second search
        viewModel.refresh()
        runCurrent()
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(1, finder.searches)
    }

    @Test
    fun `switching off shows at once, even during a search`() = runTest {
        phone.wirelessDebugging = true
        viewModel.refresh()
        runCurrent()
        phone.wirelessDebugging = false
        phone.changes.emit(Unit)
        runCurrent()
        assertEquals(R.string.off, viewModel.state.value.status)
    }
}
