plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
repositories { google(); mavenCentral() }
android {
    namespace = "freewave.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.freewave.music"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toInt() ?: 3
        versionName = "0.3.8-beta"
    }
    buildFeatures { compose = true; buildConfig = true }
    // Osobny APK na telefony i tablety oraz osobny na telewizory.
    flavorDimensions += "device"
    productFlavors {
        create("mobile") { dimension = "device" }
        create("tv") { dimension = "device" }
    }
    // Stały klucz jest w sekretach repozytorium. Bez niego Android nie przyjmie aktualizacji na starą wersję.
    val key = file("release.jks")
    if (key.exists()) signingConfigs.create("own") {
        storeFile = key
        storePassword = System.getenv("ANDROID_KEY_PASSWORD")
        keyAlias = "freewave"
        keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (key.exists()) "own" else "debug")
        }
    }
    lint { checkReleaseBuilds = false }
}
android.sourceSets.getByName("main").kotlin.srcDir("../src/commonMain/kotlin")
dependencies {
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    "mobileImplementation"("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.8.0")
    implementation("io.ktor:ktor-client-okhttp:3.3.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
}
