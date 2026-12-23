package com.prasoon.portpeek

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.prasoon.portpeek.data.unlockInstructions
import com.prasoon.portpeek.ui.MainScreen
import com.prasoon.portpeek.ui.MainViewModel
import com.prasoon.portpeek.ui.OpenSettingsActivity

/** Connects [MainScreen] to [MainViewModel], and does what only an Activity can. */
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        viewModelFactory { initializer { MainViewModel(Dependencies.portRepository(this@MainActivity)) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by viewModel.state.collectAsState()
            MainScreen(
                state = state,
                unlockInstructions = unlockInstructions(Build.MANUFACTURER),
                onOpen = ::open,
                onRetry = viewModel::refresh,
                onAddWidget = ::addWidget,
            )
        }
    }

    // Wi-Fi may have changed while the app was in the background
    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun open(screen: String) =
        startActivity(Intent(this, OpenSettingsActivity::class.java).setAction(screen))

    private fun addWidget() {
        val manager = getSystemService(AppWidgetManager::class.java)
        val asked = manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, PortWidget::class.java), null, null)
        if (!asked) Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
    }
}
