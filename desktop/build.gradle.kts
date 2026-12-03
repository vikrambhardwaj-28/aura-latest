plugins {
    kotlin("jvm")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    id("org.jetbrains.compose") version "1.7.0"
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")

    // Shared InnerTube + LRCLIB + KuGou network & parsing stack
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.cio)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    implementation(libs.ktor.client.encoding)
    implementation(libs.brotli)
    implementation(libs.json)
    implementation(libs.extractor) {
        exclude(group = "com.google.protobuf")
    }
}

val auraDesktopVersion: String = (project.findProperty("auraVersion") as? String)
    ?.trim()
    ?.removePrefix("v")
    ?.ifEmpty { null }
    ?: "1.0.3"

val generateVersionResource = tasks.register("generateVersionResource") {
    val outDir = layout.buildDirectory.dir("generated-version-res")
    val ver = auraDesktopVersion
    inputs.property("version", ver)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.mkdirs()
        dir.resolve("aura-version.txt").writeText(ver)
    }
}

kotlin {
    jvmToolchain(21)
    sourceSets["main"].kotlin.srcDirs(
        "src/main/kotlin",
        "../innertube/src/main/kotlin",
        "../lrclib/src/main/kotlin",
        "../kugou/src/main/kotlin",
    )
    sourceSets["main"].resources.srcDir(generateVersionResource)
}

configurations.configureEach {
    attributes.attribute(org.gradle.api.attributes.java.TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 25)
}

compose.desktop {
    application {
        mainClass = "com.sakayori.music.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
            )
            packageName = "Aura Music"
            packageVersion = auraDesktopVersion
            description = "Aura Music - Dynamic Black Liquid Glass for Desktop"
            copyright = "© 2026 Vikram Bhardwaj • Aura Music"
            vendor = "Vikram Bhardwaj"
            appResourcesRootDir.set(project.file("resources-bundle"))

            macOS {
                bundleID = "com.vikrambhardwaj.auramusic"
                dockName = "Aura Music"
                packageBuildVersion = "1"
                iconFile.set(project.file("macos/AppIcon.icns"))
            }

            windows {
                menuGroup = "Aura Music"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "9B7E4E5A-2D8F-4B1C-8A54-71E2C91E3A10"
                iconFile.set(project.file("windows/AppIcon.ico"))
            }
        }
    }
}
