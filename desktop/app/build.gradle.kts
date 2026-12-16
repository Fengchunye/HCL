import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJvmToolOperationTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":processors"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
}

compose.desktop {
    application {
        mainClass = "top.haicube.hcl.desktop.MainKt"
        nativeDistributions {
            // AutoMemory uses the Windows system-memory bean from com.sun.management.
            modules("java.management", "jdk.management")
            targetFormats(TargetFormat.Exe)
            packageName = "HaiCubeLauncher"
            packageVersion = "2.0.15"
            description = "HaiCubeLauncher for Windows"
            vendor = "HaiCube"
            copyright = "© HaiCube"
            windows {
                menuGroup = "HaiCubeLauncher"
                menu = true
                shortcut = true
                upgradeUuid = "6f87332a-2b33-4c8b-95c8-f0d5e700a3a2"
                perUserInstall = true
                // White circular club emblem, used for the app and installer icon.
                iconFile.set(project.file("src/main/resources/branding/hcl.ico"))
            }
        }
    }
}

val installerResourceSourceDir = project.file("src/main/resources/installer")
val installerResourceBuildDir = layout.buildDirectory.dir("compose/installer-resources").get().asFile

fun xmlAttribute(value: String): String = value
    .replace("&", "&amp;")
    .replace("\"", "&quot;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

fun prepareHclInstallerResources() {
    installerResourceBuildDir.mkdirs()
    listOf("win-banner.bmp", "win-dialog.bmp", "ShortcutPromptDlg.wxs").forEach { name ->
        project.file("src/main/resources/installer/$name")
            .copyTo(File(installerResourceBuildDir, name), overwrite = true)
    }
    val banner = xmlAttribute(File(installerResourceBuildDir, "win-banner.bmp").absolutePath)
    val dialog = xmlAttribute(File(installerResourceBuildDir, "win-dialog.bmp").absolutePath)
    val template = project.file("src/main/resources/installer/main.wxs").readText()
    val generated = template
        .replace("@HCL_INSTALLER_BANNER@", banner)
        .replace("@HCL_INSTALLER_DIALOG@", dialog)
    File(installerResourceBuildDir, "main.wxs").writeText(generated)
}

tasks.withType(AbstractJvmToolOperationTask::class.java).configureEach {
    if (name == "packageExe" || name == "packageReleaseExe") {
        // jpackage's EXE installer can show the two shortcut choices, but the
        // Compose DSL has no dedicated property for this flag.
        freeArgs.add("--win-shortcut-prompt")
        // Keep the installer branding in a resource directory: jpackage uses
        // the generated main.wxs, which points at the white circular emblem
        // banner and welcome/finish artwork.
        freeArgs.add("--resource-dir")
        freeArgs.add(installerResourceBuildDir.absolutePath)
        inputs.files(
            project.fileTree(installerResourceSourceDir) {
                include("*.wxs", "*.bmp")
            },
        ).withPropertyName("hclInstallerResources")
        doFirst { prepareHclInstallerResources() }
    }
}
