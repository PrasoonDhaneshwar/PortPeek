plugins {
    // Includes Kotlin support, so there is no separate Kotlin plugin
    id("com.android.application") version "9.1.0" apply false
    // Must match the Kotlin version that the Android plugin includes
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}
