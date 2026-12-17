plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.arianx.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.arianx.launcher"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "3.3.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
