plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.phonepad"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.phonepad"
        minSdk = 28 // BluetoothHidDevice baru ada sejak Android 9 (API 28)
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

// Sengaja tanpa library tambahan: hanya API bawaan Android.
