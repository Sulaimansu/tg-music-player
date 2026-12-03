import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// api_id / api_hash come from local.properties (tg.api.id, tg.api.hash)
// or from the TG_API_ID / TG_API_HASH environment variables (CI secrets).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val tgApiId: String = System.getenv("TG_API_ID")?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("tg.api.id") ?: "0"
val tgApiHash: String = System.getenv("TG_API_HASH")?.takeIf { it.isNotBlank() }
    ?: localProps.getProperty("tg.api.hash") ?: ""

val appVersionName: String = System.getenv("APP_VERSION")?.takeIf { it.isNotBlank() } ?: "0.2.0"

android {
    namespace = "org.sulaimansu.tgmusic"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.sulaimansu.tgmusic"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = appVersionName
        buildConfigField("int", "TG_API_ID", tgApiId)
        buildConfigField("String", "TG_API_HASH", "\"$tgApiHash\"")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            // Signed with the debug key so the APK is installable straight from Releases.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs.useLegacyPackaging = true
    }
}

dependencies {
    implementation("dev.g000sha256:tdl-coroutines:18.0.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("androidx.media3:media3-datasource:1.11.1")

    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")
}
