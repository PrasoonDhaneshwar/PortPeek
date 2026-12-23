package com.prasoon.portpeek.data

import android.content.Context
import androidx.annotation.StringRes
import com.prasoon.portpeek.R

data class Endpoint(val ip: String, val port: Int) {
    override fun toString() = "$ip:$port"
}

/** What still has to be done before there's a port to show, in order. */
enum class SetupStep { DEVELOPER_OPTIONS, WIFI, WIRELESS_DEBUGGING, DONE }

/** Everything the app and the widget show. */
data class PortState(
    val step: SetupStep,
    /** Null when it can't be read. The port may still be found. */
    val wirelessDebugging: Boolean?,
    val endpoint: Endpoint? = null,
    val searching: Boolean = false,
    val canToggle: Boolean = false,
) {
    /** The text to show in place of a port, or null if there's a port to show. */
    @get:StringRes
    val status: Int?
        get() = when {
            step == SetupStep.DEVELOPER_OPTIONS -> R.string.set_up
            wirelessDebugging == false -> R.string.off
            searching -> R.string.searching
            endpoint != null -> null
            step == SetupStep.WIFI -> R.string.no_wifi
            else -> R.string.not_found
        }

    fun smallText(context: Context): String =
        endpoint?.ip?.takeIf { status == null } ?: context.getString(R.string.title)

    fun bigText(context: Context): String =
        status?.let(context::getString) ?: endpoint?.port.toString()

    companion object {
        fun of(phone: Phone, endpoint: Endpoint?, searching: Boolean): PortState {
            val on = phone.wirelessDebugging
            val step = when {
                on != true && !phone.developerOptions -> SetupStep.DEVELOPER_OPTIONS
                phone.wifiIp == null -> SetupStep.WIFI
                on == false -> SetupStep.WIRELESS_DEBUGGING
                else -> SetupStep.DONE
            }
            return PortState(step, on, endpoint, searching, phone.canToggle)
        }
    }
}

/** Brands put the row that unlocks Developer options in different places. */
@StringRes
fun unlockInstructions(manufacturer: String): Int = when (manufacturer.lowercase()) {
    "samsung" -> R.string.step_developer_samsung
    "xiaomi", "redmi", "poco" -> R.string.step_developer_xiaomi
    else -> R.string.step_developer
}
