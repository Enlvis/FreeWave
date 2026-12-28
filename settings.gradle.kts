pluginManagement { repositories { mavenCentral(); google(); gradlePluginPortal() } }
rootProject.name = "FreeWave"
if (!providers.gradleProperty("skipAndroid").isPresent) include(":androidApp")
