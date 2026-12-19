import groovy.json.JsonSlurper
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionData = JsonSlurper().parse(file("../../version.json")) as Map<*, *>
val appVersionName = versionData["versionName"] as String
val updateRepo = (versionData["updateRepo"] as? String) ?: "Rocket-Space/XuperTV-webOS-Desktop"
val updateChannel = (versionData["releaseChannel"] as? String) ?: "stable"

fun toVersionCode(name: String): Int {
    val parts = name.trim().removePrefix("v").split(".")
    return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 10000 +
        (parts.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
        (parts.getOrNull(2)?.toIntOrNull() ?: 0)
}

val appVersionCode = toVersionCode(appVersionName)

fun sealEnv(name: String, salt: Int): String {
    val raw = (System.getenv(name) ?: "").trim()
    if (raw.isEmpty()) return ""
    val bytes = raw.toByteArray(Charsets.UTF_8)
    val out = ByteArray(bytes.size) { i ->
        (bytes[i].toInt() xor ((salt + i * 31) and 0xFF)).toByte()
    }
    return Base64.getEncoder().encodeToString(out)
}

android {
    namespace = "com.supertv.mobile"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.supertv.mobile"
        minSdk = 23
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("String", "SL_BASE", "\"${sealEnv("STARLATINO_BASE", 73)}\"")
        buildConfigField("String", "SL_USER", "\"${sealEnv("STARLATINO_USER", 109)}\"")
        buildConfigField("String", "SL_PASS", "\"${sealEnv("STARLATINO_PASS", 145)}\"")
        buildConfigField("String", "TMDB_KEY", "\"${sealEnv("TMDB_API_KEY", 181)}\"")
        buildConfigField("String", "LAMOVIE_URL", "\"${sealEnv("LAMOVIE_BASE", 217)}\"")
        buildConfigField("String", "ANDROIDLATINO", "\"${sealEnv("ANDROIDLATINO_URL", 53)}\"")
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepo\"")
        buildConfigField("String", "UPDATE_CHANNEL", "\"$updateChannel\"")
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("SUPERTV_KEYSTORE")
                ?: file("../keystore/supertv-release.jks").absolutePath
            val keystoreFile = file(keystorePath)
            if (keystoreFile.exists()) {
                storeFile = keystoreFile
                storePassword = System.getenv("SUPERTV_KEYSTORE_PASSWORD") ?: "SuperTV-Release-2026"
                keyAlias = System.getenv("SUPERTV_KEY_ALIAS") ?: "supertv"
                keyPassword = System.getenv("SUPERTV_KEY_PASSWORD")
                    ?: System.getenv("SUPERTV_KEYSTORE_PASSWORD")
                    ?: "SuperTV-Release-2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { cfg ->
                if (cfg.storeFile != null) signingConfig = cfg
            }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    val media3 = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
