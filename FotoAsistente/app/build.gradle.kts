plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.dnaevoluciona.fotoasistente"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dnaevoluciona.fotoasistente"
        // HONOR Magic 7 Pro trae Android 15 (MagicOS 9). minSdk 30 da margen y habilita
        // CONTROL_ZOOM_RATIO de Camera2 (zoom lógico multicámara).
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-beta1"

        // Ejecución nativa en el SoC Snapdragon 8 Elite (arm64). Sin ABIs x86/armv7.
        ndk { abiFilters += "arm64-v8a" }
    }

    buildTypes {
        debug {
            // Se instala junto a otras versiones y se distingue como "β1".
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-debug"
        }
        release {
            // Beta 1: sin ofuscación para facilitar diagnóstico. Firma con tu keystore al distribuir.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // ImageProxy.image (usado por ML Kit) está marcado como experimental en CameraX.
        freeCompilerArgs += listOf("-opt-in=androidx.camera.core.ExperimentalGetImage")
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    // ML en el dispositivo (modelos incluidos en la app, sin red ni permiso INTERNET).
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mlkit:object-detection:17.0.2")
}
