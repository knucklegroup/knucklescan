import java.net.URL
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

abstract class DownloadAssetFileTask : DefaultTask() {
    @get:Input
    abstract val fileUrl: Property<String>

    @get:Input
    abstract val relativePath: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun download() {
        val outputFile = outputDirectory.file(relativePath.get()).get().asFile
        if (!outputFile.exists()) {
            println("Downloading ${relativePath.get()} from ${fileUrl.get()}")
            outputFile.parentFile.mkdirs()
            URL(fileUrl.get()).openStream().use { input ->
                outputFile.outputStream().use { output -> input.copyTo(output) }
            }
        } else {
            println("Asset already present: ${outputFile.absolutePath}")
        }
    }
}

val downloadSegmentationModel = tasks.register<DownloadAssetFileTask>("downloadSegmentationModel") {
    fileUrl.set("https://github.com/pynicolas/fairscan-segmentation-model/releases/download/v1.2.0/fairscan-segmentation-model.tflite")
    relativePath.set("fairscan-segmentation-model.tflite")
    outputDirectory.set(layout.buildDirectory.dir("generated/assets/model"))
}

val downloadTessData = tasks.register<DownloadAssetFileTask>("downloadTessData") {
    fileUrl.set("https://cdn.jsdelivr.net/gh/tesseract-ocr/tessdata_fast@main/eng.traineddata")
    relativePath.set("tessdata/eng.traineddata")
    outputDirectory.set(layout.buildDirectory.dir("generated/assets/ocr"))
}

val downloadEmbedderModel = tasks.register<DownloadAssetFileTask>("downloadEmbedderModel") {
    fileUrl.set("https://storage.googleapis.com/mediapipe-models/text_embedder/universal_sentence_encoder/float32/1/universal_sentence_encoder.tflite")
    relativePath.set("use.tflite")
    outputDirectory.set(layout.buildDirectory.dir("generated/assets/embedder"))
}

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.jetbrainsKotlinAndroid)
    alias(libs.plugins.kotlinCompose)
    alias(libs.plugins.kotlinSerialization)
}

val keystoreProps = Properties()
val keystorePropsFile = rootProject.file("keystore.properties")
if (keystorePropsFile.exists()) keystoreProps.load(keystorePropsFile.inputStream())

android {
    namespace = "com.knucklescan.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.knucklescan.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            storeFile = file(keystoreProps.getProperty("storeFile", "missing.keystore"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // One APK per ABI: phones only need arm64-v8a (or armeabi-v7a on old
    // 32-bit devices). Shipping x86/x86_64 emulator ABIs quadrupled the APK.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
    buildFeatures {
        compose = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            downloadSegmentationModel,
            DownloadAssetFileTask::outputDirectory,
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            downloadTessData,
            DownloadAssetFileTask::outputDirectory,
        )
        variant.sources.assets?.addGeneratedSourceDirectory(
            downloadEmbedderModel,
            DownloadAssetFileTask::outputDirectory,
        )
    }
}

dependencies {
    implementation(project(":scanner")) {
        exclude(group = "org.openpnp", module = "opencv")
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.litert)
    implementation(libs.litert.support)
    implementation(libs.opencv.android)
    implementation(libs.tesseract)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.pdfbox)
    implementation(libs.mlkit.translate)
    implementation(libs.mediapipe.tasks.text)

    testImplementation(libs.junit)
    testImplementation(libs.assertj)
}
