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
        versionCode = 1
        versionName = "0.1"
    }
    buildFeatures { compose = true }
}
android.sourceSets.getByName("main").kotlin.srcDir("../src/commonMain/kotlin")
dependencies {
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("io.ktor:ktor-client-okhttp:3.3.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
}
