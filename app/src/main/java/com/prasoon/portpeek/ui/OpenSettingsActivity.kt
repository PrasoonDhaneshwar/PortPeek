package com.prasoon.portpeek.ui

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import android.widget.Toast
import com.prasoon.portpeek.R

class OpenSettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screens = when (intent.action) {
            ABOUT -> listOf(highlight(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), "build_number"))
            WIFI -> listOf(Intent(Settings.ACTION_WIFI_SETTINGS))
            else -> listOf(wirelessDebugging(), developerOptions())
        }
        if (screens.none(::tryOpen)) {
            Toast.makeText(this, R.string.open_failed, Toast.LENGTH_LONG).show()
        }
        finish()
    }

    private fun tryOpen(intent: Intent) = runCatching {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }.isSuccess

    /**
     * What the system sends when you long-press the Wireless debugging Quick Settings tile.
     *
     * Settings opens Developer options first, which opens Wireless debugging on top. Without NO_HISTORY,
     * going back returns to Developer options, and on Android 16 that opens Wireless debugging again.
     */
    private fun wirelessDebugging() = Intent(TileService.ACTION_QS_TILE_PREFERENCES)
        .setPackage(SETTINGS)
        .putExtra(Intent.EXTRA_COMPONENT_NAME, wirelessDebuggingTile())
        .addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)

    /**
     * HyperOS has its own tile. Given the standard name, it opens Developer options without an error,
     * so the fallback never runs. Tiles are often disabled until someone adds them, but still work here.
     */
    private fun wirelessDebuggingTile(): ComponentName {
        val xiaomi = ComponentName(SETTINGS, "$TILES.AdbWirelessDebuggingDevelopmentTile")
        val exists = runCatching {
            packageManager.getServiceInfo(xiaomi, PackageManager.MATCH_DISABLED_COMPONENTS)
        }.isSuccess
        return if (exists) xiaomi else ComponentName(SETTINGS, "$TILES.DevelopmentTiles\$WirelessDebugging")
    }

    private fun developerOptions() =
        highlight(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), "toggle_adb_wireless")

    /** Scrolls to a row. The extras are undocumented, so may be ignored. */
    private fun highlight(intent: Intent, row: String): Intent {
        val key = ":settings:fragment_args_key"
        return intent
            .putExtra(key, row)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(key, row) })
    }

    companion object {
        const val WIRELESS = "com.prasoon.portpeek.OPEN_WIRELESS"
        const val ABOUT = "com.prasoon.portpeek.OPEN_ABOUT"
        const val WIFI = "com.prasoon.portpeek.OPEN_WIFI"
        private const val SETTINGS = "com.android.settings"
        private const val TILES = "$SETTINGS.development.qstile"
    }
}
