plugins {
    alias(libs.plugins.android.application)
    // NOTE: AGP 9+ has built-in Kotlin support and registers the `kotlin` extension itself,
    // so the standalone org.jetbrains.kotlin.android plugin must NOT be applied here.
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    // Firebase AI Logic (Gemini) — reads app/google-services.json and auto-initializes Firebase.
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.anandgaur.healthfitnessai"
    // core 1.19.0 / lifecycle 2.11.0 require compiling against API 37+.
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.anandgaur.healthfitnessai"
        // Health Connect client + modern crypto require API 26+
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    // --- Core / Compose ---
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.material.icons.extended)

    // --- Navigation & ViewModel ---
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // --- Coroutines / Serialization ---
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.kotlinx.serialization.json)

    // --- Hilt DI ---
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // --- Room + SQLCipher (encrypted DB) ---
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)
    implementation(libs.androidx.security.crypto)

    // --- WorkManager ---
    implementation(libs.androidx.work.runtime.ktx)

    // --- Feature 1: Pose (MediaPipe) + CameraX ---
    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.accompanist.permissions)

    // --- Feature 2: Food (ML Kit + Firebase AI / Gemini) ---
    implementation(libs.mlkit.image.labeling)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    // App Check (auto-enforced for AI Logic). Play Integrity in release, debug provider in debug.
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    // --- Feature 3: Anomaly (TensorFlow Lite) ---
    implementation(libs.tensorflow.lite)
    implementation(libs.tensorflow.lite.gpu)

    // --- Feature 4: Wearables (Health Connect) ---
    implementation(libs.androidx.health.connect.client)

    // --- Test ---
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.android)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
