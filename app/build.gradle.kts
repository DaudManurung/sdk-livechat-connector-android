plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)

    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.imi.dolphin.livechat.app"
    compileSdk = 35


    defaultConfig {
        applicationId = "com.imi.dolphin.livechat"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.4"
    }

}


composeCompiler {
    reportsDestination = layout.buildDirectory.dir("compose_compiler")
    // stabilityConfigurationFile = rootProject.layout.projectDirectory.file("stability_config.conf")
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    // Jetpack Compose BOM (Manages Versions)
    implementation(platform(libs.androidx.compose.bom))

    configurations.all {
        resolutionStrategy {
            force("androidx.activity:activity-compose:1.8.2") // Adjust to latest version
        }
    }

    // Core Compose UI
    implementation(libs.androidx.ui)
    implementation(libs.androidx.material3) // Material 3
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.eventbus)

    // ViewModel Support for Compose
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compiler)


    // LiveData Support for Compose (Optional)
    implementation(libs.androidx.runtime.livedata)

    // Navigation for Compose
    // implementation(libs.androidx.navigation.compose)

    // Hilt for Dependency Injection (if used)
   // implementation(libs.androidx.hilt.navigation.compose)

    // Coil for Image Loading (Optional)
    implementation(libs.coil.compose)


    implementation(project(":app:dolphin-livechat"))

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
