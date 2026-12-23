package com.prasoon.portpeek

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings

/** What still has to be done before there's a port to show, in order. */
enum class SetupStep { DEVELOPER_OPTIONS, WIFI, WIRELESS_DEBUGGING, DONE }

object Setup {
    val developerOptionsUri: Uri =
        Settings.Global.getUriFor(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)

    fun next(context: Context): SetupStep {
        val wireless = AdbWifi.isEnabled(context)
        return when {
            wireless != true && !developerOptionsOn(context) -> SetupStep.DEVELOPER_OPTIONS
            AdbWifi.wifiIp() == null -> SetupStep.WIFI
            wireless == false -> SetupStep.WIRELESS_DEBUGGING
            else -> SetupStep.DONE // Also when the setting can't be read, as the port may still be found
        }
    }

    private fun developerOptionsOn(context: Context) = try {
        Settings.Global.getInt(
            context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0
        ) == 1
    } catch (e: SecurityException) {
        true // Unknown, so don't send people to switch on something that may already be on
    }

    /** Brands put the row that unlocks Developer options in different places. */
    fun unlockInstructions(): Int = when (Build.MANUFACTURER.lowercase()) {
        "samsung" -> R.string.step_developer_samsung
        "xiaomi", "redmi", "poco" -> R.string.step_developer_xiaomi
        else -> R.string.step_developer
    }
}
