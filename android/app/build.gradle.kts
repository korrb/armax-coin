plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Kunci tetap diambil dari secret GitHub (tidak pernah di-commit karena fork ini publik).
val keyFile = System.getenv("KEYSTORE_FILE").orEmpty()
val keyPass = System.getenv("KEYSTORE_PASSWORD").orEmpty()

android {
    namespace = "id.kor.armax"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.kor.armax"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "0.2.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    signingConfigs {
        if (keyFile.isNotEmpty()) create("tetap") {
            storeFile = file(keyFile)
            storeType = "PKCS12"
            storePassword = keyPass
            keyAlias = "armax"
            keyPassword = keyPass
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("tetap") ?: signingConfigs.getByName("debug")
        }
    }
    // program Go dikemas sebagai lib*.so dan harus diekstrak supaya bisa dijalankan
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.zxing:core:3.5.3")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
}
