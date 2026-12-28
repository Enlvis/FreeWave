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
        versionCode = 2
        versionName = "0.2-beta"
    }
    buildFeatures { compose = true; buildConfig = true }
    // Osobny APK na telefony i tablety oraz osobny na telewizory.
    flavorDimensions += "device"
    productFlavors {
        create("mobile") { dimension = "device" }
        create("tv") { dimension = "device" }
    }
    buildTypes {
        release {
            // Wersje beta są podpisane kluczem testowym. Przed sklepem trzeba podstawić własny klucz.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    lint { checkReleaseBuilds = false }
}
android.sourceSets.getByName("main").kotlin.srcDir("../src/commonMain/kotlin")
dependencies {
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    "mobileImplementation"("com.google.android.gms:play-services-cast-framework:22.1.0")
    implementation("io.ktor:ktor-client-okhttp:3.3.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
}
