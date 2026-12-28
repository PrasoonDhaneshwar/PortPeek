package com.prasoon.widebug

import android.annotation.SuppressLint
import android.content.Context
import com.prasoon.widebug.data.AndroidPhone
import com.prasoon.widebug.data.PortRepository
import com.prasoon.widebug.data.PortScanner
import com.prasoon.widebug.data.SavedEndpoint
import com.prasoon.widebug.widget.WidgetViews

/** Builds the one [PortRepository] that the whole app shares, and connects it to the widget. */
object Dependencies {
    @SuppressLint("StaticFieldLeak") // Only holds the application context
    @Volatile
    private var repository: PortRepository? = null

    fun portRepository(context: Context): PortRepository = repository ?: synchronized(this) {
        repository ?: context.applicationContext.let { app ->
            PortRepository(
                AndroidPhone(app),
                PortScanner(),
                SavedEndpoint(app.getSharedPreferences("state", Context.MODE_PRIVATE)),
                onState = { WidgetViews.draw(app, it) },
            )
        }.also { repository = it }
    }
}
