package com.prasoon.portpeek

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.service.quicksettings.TileService
import android.widget.Toast

class OpenSettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screens =
            if (intent.action == DEVELOPER) listOf(developerOptions())
            else listOf(wirelessDebugging(), developerOptions())
        if (screens.none(::tryOpen)) {
            Toast.makeText(this, R.string.open_failed, Toast.LENGTH_LONG).show()
        }
        finish()
    }

    private fun tryOpen(intent: Intent) = runCatching {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }.isSuccess

    /** What the system sends when you long-press the Wireless debugging Quick Settings tile. */
    private fun wirelessDebugging() = Intent(TileService.ACTION_QS_TILE_PREFERENCES)
        .setPackage(SETTINGS)
        .putExtra(
            Intent.EXTRA_COMPONENT_NAME,
            ComponentName(SETTINGS, "$SETTINGS.development.qstile.DevelopmentTiles\$WirelessDebugging")
        )

    /** The extras scroll to the Wireless debugging row. They're undocumented, so may be ignored. */
    private fun developerOptions(): Intent {
        val key = ":settings:fragment_args_key"
        val row = "toggle_adb_wireless"
        return Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(key, row)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(key, row) })
    }

    companion object {
        const val WIRELESS = "com.prasoon.portpeek.OPEN_WIRELESS"
        const val DEVELOPER = "com.prasoon.portpeek.OPEN_DEVELOPER"
        private const val SETTINGS = "com.android.settings"
    }
}
