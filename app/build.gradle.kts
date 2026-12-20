import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// ---- release signing -----------------------------------------------------------------------------
// The keystore never lives in this repo. Two ways in, both git-ignored:
//   * keystore.properties next to this file (storeFile, storePassword, keyAlias, keyPassword), or
//   * environment variables, which is how CI does it: STILL_KEYSTORE, STILL_KEYSTORE_PASSWORD,
//     STILL_KEY_ALIAS, STILL_KEY_PASSWORD.
// With neither, release falls back to the debug key, so a fresh clone and pull requests still build.
val keyProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun signingValue(prop: String, env: String): String? =
    keyProps.getProperty(prop)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }

val releaseStore = signingValue("storeFile", "STILL_KEYSTORE")?.let { rootProject.file(it) }
val hasReleaseKey = releaseStore?.exists() == true

android {
    namespace = "com.still.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.still.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.6.1"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStore
                storePassword = signingValue("storePassword", "STILL_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "STILL_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "STILL_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // The permanent key when it is there, the debug key otherwise (a fresh clone, a pull request).
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // The pause screen is a Compose view inside a service window, so it needs the view-tree owners by hand.
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")

    testImplementation("junit:junit:4.13.2")
    // org.json is part of the Android framework, so on a JVM it is a stub that throws. The real one lets the
    // codec be tested off a device — which is the whole reason the codec lives in Thoughts.kt.
    testImplementation("org.json:json:20240303")
}
