
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sobrabot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sobrabot"
        minSdk = 26
        targetSdk = 32
        versionCode = 1
        versionName = "0.1-alpha"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}
