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

val appVersionName: String = System.getenv("APP_VERSION")?.takeIf { it.isNotBlank() } ?: "0.3.0"
// versionCode must grow with every release or Android refuses to update the installed app.
val appVersionCode: Int = appVersionName.split(".").mapNotNull { it.takeWhile { c -> c.isDigit() }.toIntOrNull() }
    .let { p -> (p.getOrElse(0) { 0 }) * 10000 + (p.getOrElse(1) { 0 }) * 100 + (p.getOrElse(2) { 0 }) }

// Release signing: a persistent keystore supplied by CI secrets (never committed).
val ksPath: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }

android {
    namespace = "org.sulaimansu.tgmusic"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.sulaimansu.tgmusic"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("int", "TG_API_ID", tgApiId)
        buildConfigField("String", "TG_API_HASH", "\"$tgApiHash\"")
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        if (ksPath != null) {
            create("tgrelease") {
                storeFile = file(ksPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            // CI builds use the persistent release key; local builds without it fall back to the debug key.
            signingConfig = if (ksPath != null) signingConfigs.getByName("tgrelease") else signingConfigs.getByName("debug")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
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

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.15.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
