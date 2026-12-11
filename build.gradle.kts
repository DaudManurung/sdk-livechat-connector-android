import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.util.Properties
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.android.library)
    // Hanya dipakai task singleAar (fat AAR). `apply false`: tidak memengaruhi build biasa.
    id("com.gradleup.shadow") version "8.3.5" apply false
}

// Versi SDK: SATU sumber di version.properties (sdkVersion). Dipakai nama AAR, BuildConfig.SDK_VERSION,
// dan metadata SBOM/notices di dalam AAR tunggal. Aturan naik versi: CHANGELOG.md.
// (Bukan di gradle.properties: file itu berisi setelan lokal per mesin.)
val sdkVersion: String = run {
    val props = Properties()
    rootProject.file("version.properties").inputStream().use { props.load(it) }
    props.getProperty("sdkVersion") ?: throw GradleException("sdkVersion tidak ada di version.properties")
}
version = sdkVersion

android {
    namespace = "com.imi.dolphin.livechat"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
        multiDexEnabled = true
        buildConfigField("String", "SDK_VERSION", "\"$sdkVersion\"")
    }

    buildFeatures {
        buildConfig = true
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
    libraryVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "dolphin-livechat-${buildType.name}-$sdkVersion.aar"
        }
    }
}

dependencies {
    implementation(libs.adapter.rxjava3)
    implementation(libs.converter.gson)
    implementation(libs.eventbus)
    implementation(libs.logging.interceptor)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.rxandroid)
    implementation(libs.rxjava3)
    implementation(libs.timber)
    compileOnly("androidx.annotation:annotation:1.8.1") // @NonNull/@Nullable di kode STOMP; anotasi saja, tidak jadi dependency AAR

    testImplementation(libs.junit)
    testImplementation("org.json:json:20231013") // org.json asli buat unit test JVM (android.jar cuma stub)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)

}

// ---------------------------------------------------------------------------------------------
// AAR tunggal: SDK + library pihak ketiga digabung dalam satu AAR, package library digeser
// (relocation) supaya tidak bentrok dengan library yang sudah ada di app client.
//   ./gradlew singleAar   ->  build/outputs/aar-single/dolphin-livechat-<sdkVersion>.aar
// ---------------------------------------------------------------------------------------------
val embeddedGroups = setOf(
    "com.squareup.okhttp3", "com.squareup.okio", "com.squareup.retrofit2", "com.google.code.gson",
    "io.reactivex.rxjava3", "org.reactivestreams", "org.greenrobot", "com.jakewharton.timber",
)
val shadedPrefix = "com.imi.dolphin.livechat.shaded"
val singleDir = layout.buildDirectory.dir("singleAar")

// 1) Kumpulkan classes.jar dari tiap library yang di-embed (AAR di-unzip, JAR disalin).
val collectEmbeddedLibs = tasks.register("collectEmbeddedLibs") {
    notCompatibleWithConfigurationCache("packaging fat AAR")
    val out = singleDir.map { it.dir("embedded") }
    val artifacts = configurations.getByName("releaseRuntimeClasspath").incoming.artifactView { isLenient = true }.artifacts
    inputs.files(artifacts.artifactFiles)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile.apply { deleteRecursively(); mkdirs() }
        artifacts.artifacts.forEach { a ->
            val id = a.id.componentIdentifier as? ModuleComponentIdentifier ?: return@forEach
            if (id.group !in embeddedGroups) return@forEach
            val name = "${id.group}-${id.module}-${id.version}"
            if (a.file.extension == "aar") {
                copy {
                    from(zipTree(a.file)) { include("classes.jar") }
                    into(dir)
                    rename("classes.jar", "$name.jar")
                }
            } else if (a.file.extension == "jar") {
                copy { from(a.file); into(dir); rename { "$name.jar" } }
            }
        }
        logger.lifecycle("embedded: " + dir.listFiles()!!.map { it.name }.sorted())

        // Penjaga kepatuhan: setiap library yang di-embed harus tercatat di legal/sbom.cdx.json.
        val embedded = artifacts.artifacts.mapNotNull { a ->
            (a.id.componentIdentifier as? ModuleComponentIdentifier)
                ?.takeIf { it.group in embeddedGroups && a.file.extension in setOf("jar", "aar") }
                ?.let { "${it.group}:${it.module}:${it.version}" }
        }.toSet()
        @Suppress("UNCHECKED_CAST")
        val sbom = (groovy.json.JsonSlurper().parse(layout.projectDirectory.file("legal/sbom.cdx.json").asFile) as Map<String, Any>)
        @Suppress("UNCHECKED_CAST")
        val listed = (sbom["components"] as List<Map<String, Any>>).map { "${it["group"]}:${it["name"]}:${it["version"]}" }.toSet()
        val missing = embedded - listed
        if (missing.isNotEmpty()) {
            throw GradleException("legal/sbom.cdx.json dan THIRD_PARTY_NOTICES.txt belum memuat: $missing. Perbarui sebelum merilis AAR tunggal.")
        }
    }
}

// 2) Unzip AAR hasil assembleRelease.
val aarFile = layout.buildDirectory.file("outputs/aar/dolphin-livechat-release-$sdkVersion.aar")
val unpackSdkAar = tasks.register<Sync>("unpackSdkAar") {
    dependsOn("assembleRelease")
    from(aarFile.map { zipTree(it) })
    into(singleDir.map { it.dir("aar") })
}

// 3) Gabung classes.jar SDK + library, geser package.
val shadowSdk = tasks.register<ShadowJar>("shadowSdk") {
    dependsOn(unpackSdkAar, collectEmbeddedLibs)
    from(singleDir.map { it.file("aar/classes.jar") }.map { zipTree(it) })
    from(singleDir.map { it.dir("embedded") }.map { fileTree(it) { include("*.jar") }.files.map { f -> zipTree(f) } })
    archiveFileName.set("classes.jar")
    destinationDirectory.set(singleDir.map { it.dir("shaded") })
    isZip64 = true
    includeEmptyDirs = false

    relocate("okhttp3", "$shadedPrefix.okhttp3")
    relocate("okio", "$shadedPrefix.okio")
    relocate("retrofit2", "$shadedPrefix.retrofit2")
    relocate("com.google.gson", "$shadedPrefix.gson")
    relocate("io.reactivex", "$shadedPrefix.rx")
    relocate("org.reactivestreams", "$shadedPrefix.reactivestreams")
    relocate("timber.log", "$shadedPrefix.timber")
    // Salinan StompProtocolAndroid (MIT, dimodifikasi untuk 3Dolphins): digeser juga supaya tidak bentrok
    // dengan app yang memakai library aslinya.
    relocate("ua.naiksoftware.stomp", "$shadedPrefix.stomp")
    // EventBus bagian dari API publik SDK: dipindah ke package SDK yang stabil.
    relocate("org.greenrobot.eventbus", "com.imi.dolphin.livechat.eventbus")

    exclude("META-INF/versions/**", "META-INF/proguard/**", "META-INF/maven/**", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    exclude("module-info.class", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES")
}

// 4) consumer rules AAR tunggal: rules asli (nama disesuaikan) + rules library yang digeser.
val singleAarRules = tasks.register("singleAarRules") {
    notCompatibleWithConfigurationCache("packaging fat AAR")
    dependsOn(unpackSdkAar)
    val base = singleDir.map { it.file("aar/proguard.txt") }
    val extra = layout.projectDirectory.file("consumer-rules-single.pro")
    val out = singleDir.map { it.file("proguard-single.txt") }
    inputs.file(extra)
    outputs.file(out)
    doLast {
        val merged = base.get().asFile.readText()
            .replace("retrofit2.", "$shadedPrefix.retrofit2.")
            .replace("io.reactivex.", "$shadedPrefix.rx.") +
            "\n" + extra.asFile.readText()
        out.get().asFile.writeText(merged)
    }
}

// 5) Rakit ulang AAR: isi AAR asli, classes.jar dan proguard.txt diganti.
tasks.register<Zip>("singleAar") {
    notCompatibleWithConfigurationCache("packaging fat AAR")
    dependsOn(shadowSdk, singleAarRules)
    archiveFileName.set("dolphin-livechat-$sdkVersion.aar")
    destinationDirectory.set(layout.buildDirectory.dir("outputs/aar-single"))
    from(singleDir.map { it.dir("aar") }) { exclude("classes.jar", "proguard.txt") }
    from(singleDir.map { it.file("shaded/classes.jar") })
    from(singleDir.map { it.file("proguard-single.txt") }) { rename { "proguard.txt" } }
    from(layout.projectDirectory.dir("legal")) {
        into("assets/dolphin-livechat")
        filter { line -> line.replace("@SDK_VERSION@", sdkVersion) }
    }
    doLast {
        logger.lifecycle("AAR tunggal: ${archiveFile.get().asFile}")
    }
}
