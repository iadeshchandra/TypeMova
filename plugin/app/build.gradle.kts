import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.parcelize")
}


// Release signing (security queue 7): credentials come ONLY from the
// untracked keystore.properties at THIS Gradle root (gitignored: *.jks,
// *.keystore, keystore.properties) or from environment variables -- never
// from anything committed. CI writes keystore.properties from GitHub
// secrets and fails the run if they are missing (docs/release/*.proposed);
// a local/F-Droid build with no credentials stays unsigned on purpose
// (F-Droid signs with its own key), but a PARTIAL set is a hard error
// instead of a silently unsigned "release".
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}
fun signingValue(property: String, env: String): String? =
    keystoreProperties.getProperty(property)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("storeFile", "TYPEMOVA_KEYSTORE_FILE")
val releaseStorePassword = signingValue("storePassword", "TYPEMOVA_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "TYPEMOVA_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "TYPEMOVA_KEY_PASSWORD")
val releaseSigningValues = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
val hasReleaseSigning = releaseSigningValues.all { it != null }
require(hasReleaseSigning || releaseSigningValues.all { it == null }) {
    "Partial release signing config: set all of storeFile/storePassword/keyAlias/keyPassword " +
        "in keystore.properties (or TYPEMOVA_KEYSTORE_FILE/TYPEMOVA_KEYSTORE_PASSWORD/" +
        "TYPEMOVA_KEY_ALIAS/TYPEMOVA_KEY_PASSWORD), or none of them."
}

android {
    namespace = "app.typemova.keyboard.gif"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.typemova.keyboard.gif"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }
    signingConfigs {

        // Pinned DEBUG signing (easy-test system): committed debug.keystore
        // (password "android", alias androiddebugkey) so every CI test APK
        // has the SAME signature and updates in place on a tester's phone.
        // SECURITY: this key is public by design -- anyone can sign a
        // "debug" APK with it. It must NEVER sign a release build; release
        // signing stays secret-only (above). Test APKs are labelled test.
        getByName("debug") {
            storeFile = rootProject.file("../debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storeType = "PKCS12"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                // V1 (JAR) signing stays ON: minSdk is 23 and the V2 scheme
                // needs Android 7.0 / API 24+, so a V2-only APK would not
                // install on API 23 at all. V1's known weakness (files not
                // covered by the signature) is mitigated by V2+V3 being
                // verified on every API 24+ device. Revisit only if/when
                // minSdk rises to 24 -- then set enableV1Signing = false
                // in app, plugin and ai-plugin together (queue 7 doc).
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                // V4 is for Play incremental delivery (sidecar .idsig);
                // TypeMova ships direct APKs, so keep it off explicitly.
                enableV4Signing = false
            }
        }
    }
    buildTypes {
        release {
            // Anti-clone/size: R8 minify + resource shrink like the main app.
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    buildFeatures { aidl = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // Queue 6 (M5): encrypted GIF key storage, same version as the keyboard.
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    testImplementation("junit:junit:4.13.2")
}
