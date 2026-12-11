import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

// Credential dan profil uji dibaca dari tools/depcheck/local.properties (tidak di-commit) atau environment variable.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
fun cfg(key: String, default: String = ""): String =
    localProps.getProperty(key) ?: System.getenv(key.uppercase().replace('.', '_')) ?: default
fun str(v: String) = "\"" + v.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "com.imi.dolphin.depcheck"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "com.imi.dolphin.depcheck"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "CLIENT_ID", str(cfg("dolphin.clientId")))
        buildConfigField("String", "CLIENT_SECRET", str(cfg("dolphin.clientSecret")))
        buildConfigField("String", "CHANNEL_URL", str(cfg("dolphin.channelUrl")))
        buildConfigField("String", "USERNAME", str(cfg("dolphin.username", "sdk-regression")))
        buildConfigField("String", "EMAIL", str(cfg("dolphin.email", "sdk-regression@example.com")))
        buildConfigField("String", "PHONE", str(cfg("dolphin.phone", "080000000000")))
        buildConfigField("String", "TEST_MESSAGE", str(cfg("dolphin.testMessage", "halo")))
        buildConfigField("boolean", "EXPECT_GENERATIVE", cfg("dolphin.expectGenerative", "false"))
    }
    buildTypes {
        release {
            // Uji kondisi terketat: R8 minify aktif, rule app KOSONG. Semua rule harus datang dari AAR.
            isMinifyEnabled = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    // SATU-SATUNYA dependency: AAR tunggal. Tidak ada AndroidX, OkHttp, Retrofit, RxJava, Gson, EventBus, Timber.
    implementation(fileTree("libs") { include("*.aar") })
}
