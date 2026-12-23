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
        showGuide(searching)
    }

    /** Shows only the next thing to do. Coming back from Settings refreshes it, so it moves on by itself. */
    private fun showGuide(searching: Boolean) {
        val step = Setup.next(this)
        val endpoint = PortState.endpoint(this)
        val done = step == SetupStep.DONE
        val title = findViewById<TextView>(R.id.guide_title)
        val text = findViewById<TextView>(R.id.guide_text)
        val open = findViewById<TextView>(R.id.open)

        title.text =
            if (done) getString(R.string.connect_title)
            else getString(R.string.step_title, step.ordinal + 1, SetupStep.DONE.ordinal)
        text.text = when (step) {
            SetupStep.DEVELOPER_OPTIONS -> getString(Setup.unlockInstructions())
            SetupStep.WIFI -> getString(R.string.step_wifi)
            SetupStep.WIRELESS_DEBUGGING -> getString(R.string.step_wireless)
            SetupStep.DONE ->
                if (endpoint != null) getString(R.string.connect, "${endpoint.ip}:${endpoint.port}")
                else getString(R.string.connect_not_found)
        }
        // Until the first search ends, there's no telling which text applies
        val guide = if (done && searching && endpoint == null) View.GONE else View.VISIBLE
        title.visibility = guide
        text.visibility = guide

        val (label, screen) = when (step) {
            SetupStep.DEVELOPER_OPTIONS -> R.string.open_about to OpenSettingsActivity.ABOUT
            SetupStep.WIFI -> R.string.open_wifi to OpenSettingsActivity.WIFI
            else -> R.string.open_wireless to OpenSettingsActivity.WIRELESS
        }
        open.setText(label)
        open.setOnClickListener {
            startActivity(Intent(this, OpenSettingsActivity::class.java).setAction(screen))
        }

        // Neither is any use before Developer options is on
        val later = if (step == SetupStep.DEVELOPER_OPTIONS) View.GONE else View.VISIBLE
        findViewById<View>(R.id.refresh).visibility = later
        findViewById<View>(R.id.toggle_section).visibility = later
    }

    private fun addWidget() {
        val manager = getSystemService(AppWidgetManager::class.java)
        val asked = manager.isRequestPinAppWidgetSupported &&
            manager.requestPinAppWidget(ComponentName(this, PortWidget::class.java), null, null)
        if (!asked) Toast.makeText(this, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
    }
}
