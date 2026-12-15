import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.jvm.tasks.Jar

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val defaultServerUrl = providers.gradleProperty("hclDefaultServerUrl")
    .orElse("https://hcl.fengchunye.top")
    .get()

android {
    namespace = "top.haicube.hcl"
    compileSdk = 37
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "top.haicube.hcl"
        minSdk = 26
        targetSdk = 37
        versionCode = 42
        versionName = "2.0.8"
        buildConfigField(
            "String",
            "DEFAULT_SERVER_URL",
            "\"${defaultServerUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
    }

    buildTypes {
        debug {
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // The JVM loads the game bridge by file name from java.library.path.
        jniLibs.useLegacyPackaging = true
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

/** A game-side JAR (Forge processor driver, vanilla target reader) packaged as an asset. */
abstract class CopyJarAsset : DefaultTask() {
    @get:InputFile
    abstract val jarFile: RegularFileProperty

    @get:Input
    abstract val assetName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val directory = outputDir.get().asFile
        directory.mkdirs()
        jarFile.get().asFile.copyTo(directory.resolve(assetName.get()), overwrite = true)
    }
}

val copyProcessorsJar = tasks.register<CopyJarAsset>("copyProcessorsJar") {
    jarFile.set(project(":processors").tasks.named<Jar>("jar").flatMap { it.archiveFile })
    assetName.set("millida-processors.jar")
}

val copyTouchAgentJar = tasks.register<CopyJarAsset>("copyTouchAgentJar") {
    jarFile.set(project(":touchagent").tasks.named<Jar>("jar").flatMap { it.archiveFile })
    assetName.set("hcl-touch-agent.jar")
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyProcessorsJar, CopyJarAsset::outputDir)
        variant.sources.assets?.addGeneratedSourceDirectory(copyTouchAgentJar, CopyJarAsset::outputDir)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.08.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("androidx.datastore:datastore-preferences:1.2.1")

    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation(project(":runtime"))

    debugImplementation("androidx.compose.ui:ui-tooling")
}
