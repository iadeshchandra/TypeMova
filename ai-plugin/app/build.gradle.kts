plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.typemova.keyboard.ai"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.typemova.keyboard.ai"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        // llama.cpp (future native bridge) ships arm64 + x86_64; 32-bit ARM
        // cannot hold a useful GGUF model in its address space. See
        // ../docs/OFFLINE-AI-PLUGIN.md "Device limits".
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
