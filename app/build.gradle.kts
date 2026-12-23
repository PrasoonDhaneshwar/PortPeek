plugins {
    id("com.android.application")
}

android {
    namespace = "com.prasoon.portpeek"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.prasoon.portpeek"
        minSdk = 30 // Wireless debugging arrived in Android 11
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
