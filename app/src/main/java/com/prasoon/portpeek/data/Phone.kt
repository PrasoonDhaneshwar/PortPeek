package com.prasoon.portpeek.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import java.net.NetworkInterface

/** What PortPeek needs to know about the phone. An interface so that tests can fake it. */
interface Phone {
    /** Null when this Android build doesn't let apps read the setting. */
    val wirelessDebugging: Boolean?
    val developerOptions: Boolean

    /** Null when not connected to Wi-Fi. */
    val wifiIp: String?
    val canToggle: Boolean

    /** Emits whenever wireless debugging or Developer options is switched on or off. */
    val changes: Flow<Unit>

    fun setWirelessDebugging(on: Boolean)
}

class AndroidPhone(private val context: Context) : Phone {

    override val wirelessDebugging: Boolean?
        get() = read(ADB_WIFI)

    override val developerOptions: Boolean
        // If unknown, don't send people to switch on something that may already be on
        get() = read(Settings.Global.DEVELOPMENT_SETTINGS_ENABLED) ?: true

    override val wifiIp: String?
        get() = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && it.name.startsWith("wlan") }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address }
            ?.hostAddress

    override val canToggle: Boolean
        get() = context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    override val changes: Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        WATCHED_SETTINGS.forEach {
            context.contentResolver.registerContentObserver(it, false, observer)
        }
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }

    override fun setWirelessDebugging(on: Boolean) {
        Settings.Global.putInt(context.contentResolver, ADB_WIFI, if (on) 1 else 0)
    }

    private fun read(setting: String): Boolean? = try {
        Settings.Global.getInt(context.contentResolver, setting, 0) == 1
    } catch (e: SecurityException) {
        Log.w("PortPeek", "Can't read $setting", e)
        null
    }

    companion object {
        private const val ADB_WIFI = "adb_wifi_enabled"

        val WATCHED_SETTINGS: List<Uri> =
            listOf(ADB_WIFI, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED)
                .map { Settings.Global.getUriFor(it) }
    }
}
