import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("com.android.application") version "9.0.1" apply false
    kotlin("multiplatform") version "2.3.10"
    id("org.jetbrains.compose") version "1.10.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.10"
}
repositories { mavenCentral(); google() }
// JavaFX ma osobne biblioteki dla każdego systemu, więc paczkę buduje się na tym, na który jest.
val arm = System.getProperty("os.arch") == "aarch64"
val javafx = System.getProperty("os.name").lowercase().let { if (it.startsWith("windows")) "win" else if (it.startsWith("mac")) "mac" else "linux" } + if (arm) "-aarch64" else ""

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
                for (module in listOf("base","graphics","media"))
                    implementation("org.openjfx:javafx-$module:21.0.6:$javafx")
                implementation("net.java.dev.jna:jna:5.17.0")
            }
        }
    }
}
compose.desktop {
    application {
        mainClass = "MainKt"
        jvmArgs("-Dapple.awt.application.appearance=NSAppearanceNameDarkAqua", "--enable-native-access=ALL-UNNAMED",
            // Po tym numerze aplikacja poznaje, że na GitHubie jest nowsza wersja.
            "-Dfreewave.build=${System.getenv("GITHUB_RUN_NUMBER") ?: 0}")
        nativeDistributions {
            targetFormats(TargetFormat.Deb)
            packageName = "FreeWave"
            packageVersion = "0.4.0"
            description = "Odtwarzacz muzyki FreeWave"
            vendor = "FreeWave"
            modules("java.logging", "java.management", "java.xml", "jdk.crypto.ec", "jdk.jfr", "jdk.unsupported")
            // Instalatory na Windows i Maca powstają z folderu aplikacji w desktop/installer.
            windows { iconFile.set(file("desktop/icon.ico")) }
            linux {
                iconFile.set(file("desktop/icon.png"))
                packageName = "freewave"
                menuGroup = "AudioVideo;Audio;Player;"
                appCategory = "sound"
            }
            macOS {
                iconFile.set(file("desktop/icon.icns"))
                bundleID = "app.freewave.music"
                // Mac nie przyjmuje numeru zaczynającego się od zera.
                packageVersion = "1.0.4"
            }
        }
    }
}
