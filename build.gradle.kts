import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.imi.dolphin.livechat"
    version = 1.0+1
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
        multiDexEnabled = true
    }

    buildTypes {
        debug {
            isJniDebuggable = true
        }
        release {
//            isMinifyEnabled = true
//            proguardFiles(
//                getDefaultProguardFile("proguard-android-optimize.txt"),
//                "proguard-rules.pro"
//            )
            multiDexEnabled = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = JavaVersion.VERSION_11.toString()
    }

    // Output AAR: dolphin-livechat-<buildType>-yyMMdd-HHmm.aar
    val buildStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMdd-HHmm"))
    libraryVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "dolphin-livechat-${buildType.name}-$buildStamp.aar"
        }
    }
}

dependencies {
    implementation(libs.adapter.rxjava3)
    implementation(libs.converter.gson)
    implementation(libs.eventbus)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.java.websocket)
    implementation(libs.logging.interceptor)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.rxandroid)
    implementation(libs.rxjava3)
    implementation(libs.timber)
    implementation(libs.androidx.core.ktx)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20231013") // org.json asli buat unit test JVM (android.jar cuma stub)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)

}
