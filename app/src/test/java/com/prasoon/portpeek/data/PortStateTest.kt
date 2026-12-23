package com.prasoon.portpeek.data

import com.prasoon.portpeek.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PortStateTest {
    private val endpoint = Endpoint("192.168.1.20", 39341)

    private fun step(phone: FakePhone) = PortState.of(phone, null, searching = false).step

    @Test
    fun `steps come in order`() {
        val phone = FakePhone(wirelessDebugging = false, developerOptions = false, wifiIp = null)
        assertEquals(SetupStep.DEVELOPER_OPTIONS, step(phone))
        phone.developerOptions = true
        assertEquals(SetupStep.WIFI, step(phone))
        phone.wifiIp = "192.168.1.20"
        assertEquals(SetupStep.WIRELESS_DEBUGGING, step(phone))
        phone.wirelessDebugging = true
        assertEquals(SetupStep.DONE, step(phone))
    }

    @Test
    fun `an unreadable setting doesn't block the search`() {
        assertEquals(SetupStep.DONE, step(FakePhone(wirelessDebugging = null)))
    }

    @Test
    fun `status says why there's no port`() {
        fun status(step: SetupStep, on: Boolean, searching: Boolean = false) =
            PortState(step, on, null, searching).status
        assertEquals(R.string.set_up, status(SetupStep.DEVELOPER_OPTIONS, false))
        assertEquals(R.string.off, status(SetupStep.WIRELESS_DEBUGGING, false))
        assertEquals(R.string.off, status(SetupStep.WIFI, false))
        assertEquals(R.string.no_wifi, status(SetupStep.WIFI, true))
        assertEquals(R.string.searching, status(SetupStep.DONE, true, searching = true))
        assertEquals(R.string.not_found, status(SetupStep.DONE, true))
    }

    @Test
    fun `a known port is shown, except while searching or off`() {
        assertNull(PortState(SetupStep.DONE, true, endpoint).status)
        assertEquals(
            R.string.searching, PortState(SetupStep.DONE, true, endpoint, searching = true).status
        )
        assertEquals(
            R.string.off, PortState(SetupStep.WIRELESS_DEBUGGING, false, endpoint).status
        )
    }

    @Test
    fun `brands get their own instructions`() {
        assertEquals(R.string.step_developer_xiaomi, unlockInstructions("Xiaomi"))
        assertEquals(R.string.step_developer_samsung, unlockInstructions("samsung"))
        assertEquals(R.string.step_developer, unlockInstructions("Google"))
    }
}
