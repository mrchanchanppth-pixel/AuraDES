import java.net.URI
import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreBase64Env = System.getenv("KEYSTORE_BASE64")?.trim().orEmpty()
val keystorePasswordEnv = System.getenv("KEYSTORE_PASSWORD")?.trim().orEmpty()
val keyAliasEnv = System.getenv("KEY_ALIAS")?.trim().orEmpty()
val keyPasswordEnv = System.getenv("KEY_PASSWORD")?.trim().orEmpty().ifEmpty { keystorePasswordEnv }

val hasReleaseSigningSecrets = keystoreBase64Env.isNotEmpty() &&
    keystorePasswordEnv.isNotEmpty() &&
    keyAliasEnv.isNotEmpty() &&
    keyPasswordEnv.isNotEmpty()

android {
    namespace = "com.aurades.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aurades.app"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseSigningSecrets) {
            create("release") {
                val decodedKeystoreFile = layout.buildDirectory
                    .file("signing/release-keystore.jks")
                    .get()
                    .asFile
                decodedKeystoreFile.parentFile?.mkdirs()
                decodedKeystoreFile.writeBytes(Base64.getMimeDecoder().decode(keystoreBase64Env))

                storeFile = decodedKeystoreFile
                storePassword = keystorePasswordEnv
                keyAlias = keyAliasEnv
                keyPassword = keyPasswordEnv
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            ndk {
                abiFilters.addAll(listOf("arm64-v8a"))
            }
            signingConfig = if (hasReleaseSigningSecrets) {
                signingConfigs.getByName("release")
            } else {
                logger.lifecycle("Release signing secrets not set; falling back to debug signing config.")
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            ndk {
                // Include x86_64 strictly in debug/androidTest builds so LiteRT/YAMNet runs natively
                // on x86_64 GitHub Actions emulators while release remains strictly arm64-v8a.
                abiFilters.addAll(listOf("arm64-v8a", "x86_64"))
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += "tflite"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES,NOTICE*,LICENSE*}"
            excludes += "/META-INF/versions/9/previous-compilation-data.bin"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.google.ai.edge.litert:litert:1.4.2")
    implementation("com.google.ai.edge.litert:litert-api:1.4.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("org.json:json:20240303")

    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Idempotent, CI-safe YAMNet offline model fetch (gracefully warns and skips if offline)
val downloadYamnetModel by tasks.registering {
    group = "audio"
    description = "Downloads Google's offline quantized YAMNet TFLite model into assets/models/yamnet.tflite if absent."
    val modelFile = layout.projectDirectory.file("src/main/assets/models/yamnet.tflite").asFile
    outputs.upToDateWhen { modelFile.exists() && modelFile.length() > 1_000_000L }

    doLast {
        if (modelFile.exists() && modelFile.length() > 1_000_000L) {
            logger.lifecycle("YAMNet offline model already present (${modelFile.length()} bytes).")
            return@doLast
        }
        val mirrorUrls = listOf(
            "https://storage.googleapis.com/mediapipe-models/audio_classifier/yamnet/float32/1/yamnet.tflite",
            "https://huggingface.co/litert-community/MediaPipe-AudioClassifier-YAMNet/resolve/main/yamnet.tflite"
        )
        modelFile.parentFile?.mkdirs()
        val tempFile = File(modelFile.parentFile, "yamnet.tflite.part")
        var downloaded = false
        for (url in mirrorUrls) {
            try {
                val conn = URI(url).toURL().openConnection().apply {
                    connectTimeout = 10_000
                    readTimeout = 20_000
                }
                conn.getInputStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (tempFile.exists() && tempFile.length() > 1_000_000L) {
                    if (modelFile.exists()) modelFile.delete()
                    tempFile.renameTo(modelFile)
                    logger.lifecycle("Bundled offline YAMNet model from $url (${modelFile.length()} bytes).")
                    downloaded = true
                    break
                }
            } catch (ex: Exception) {
                logger.warn("Unable to download YAMNet from $url (${ex.message}); trying fallback.")
            } finally {
                if (!downloaded && tempFile.exists()) tempFile.delete()
            }
        }
        if (!downloaded) {
            logger.warn("YAMNet model unavailable offline — app will build and run cleanly with adaptive heuristic fallback.")
        }
    }
}

tasks.named("preBuild") {
    dependsOn(downloadYamnetModel)
}
