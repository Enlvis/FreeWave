plugins {
    id("com.android.application") version "9.0.1" apply false
    kotlin("multiplatform") version "2.3.10"
    id("org.jetbrains.compose") version "1.10.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
}
repositories { mavenCentral(); google() }
kotlin {
    iosArm64(); iosSimulatorArm64(); iosX64()
    targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
        binaries.framework { baseName = "Shared"; isStatic = true }
    }
    jvm("desktop")

    sourceSets {
        commonTest.dependencies { implementation(kotlin("test")) }
        // Wspólny kod dla platform, które rysują przez Skię: iOS i komputera.
        iosMain.get().kotlin.srcDir("src/skikoMain/kotlin")
        iosMain.dependencies { implementation("io.ktor:ktor-client-darwin:3.3.3") }
        commonMain.dependencies {
            implementation("io.ktor:ktor-client-core:3.3.3")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
            implementation("org.jetbrains.compose.material3:material3:1.9.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.10.0")
            implementation("org.jetbrains.compose.ui:ui:1.10.0")
        }
        named("desktopMain") {
            kotlin.srcDir("src/skikoMain/kotlin")
            dependencies {
                implementation("io.ktor:ktor-client-cio:3.3.3")
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
                for (module in listOf("base","graphics","media","swing"))
                    implementation("org.openjfx:javafx-$module:21.0.6:win")
            }
        }
    }
}
compose.desktop { application { mainClass = "MainKt" } }
