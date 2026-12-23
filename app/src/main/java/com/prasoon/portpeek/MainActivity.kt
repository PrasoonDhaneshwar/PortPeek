package com.prasoon.portpeek

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.main)
        findViewById<View>(R.id.add).setOnClickListener { addWidget() }
        findViewById<View>(R.id.refresh).setOnClickListener { refresh() }
        findViewById<View>(R.id.open).setOnClickListener {
            startActivity(
                Intent(this, OpenSettingsActivity::class.java).setAction(OpenSettingsActivity.WIRELESS)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val ready = AdbWifi.canToggle(this)
        findViewById<TextView>(R.id.toggle_status)
            .setText(if (ready) R.string.toggle_ready else R.string.toggle_setup)
        findViewById<View>(R.id.command).visibility = if (ready) View.GONE else View.VISIBLE
        refresh()
    }

    private fun refresh() {
        show(searching = true)
        thread {
            PortState.refresh(applicationContext)
            runOnUiThread { show(searching = false) }
        }
    }

    private fun show(searching: Boolean) {
        val (small, big) = PortState.text(this, searching)
        findViewById<TextView>(R.id.small).text = small
        findViewById<TextView>(R.id.big).text = big
    }

    private fun addWidget() {
        val manager = getSystemService(AppWidgetManager::class.java)
        val asked = manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, PortWidget::class.java), null, null)
        if (!asked) Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
    }
}
