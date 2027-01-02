plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Official release signing is deliberately separate from Android's debug key.
// Never commit the keystore or any of its passwords to this repository.
val releaseStoreFile = System.getenv("KEYSTORE_FILE").orEmpty()
val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD").orEmpty()
val releaseKeyAlias = System.getenv("KEY_ALIAS").orEmpty()
val releaseKeyPassword = System.getenv("KEY_PASSWORD").orEmpty()
val hasReleaseSigning = listOf(
    releaseStoreFile,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { it.isNotBlank() }

val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    description = "Ensures an official release uses the configured release keystore."
    doLast {
        check(hasReleaseSigning) {
            "Official release signing is not configured. Set KEYSTORE_FILE, " +
                "KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD. Refusing release build."
        }
        check(file(releaseStoreFile).isFile) {
            "Release keystore does not exist at KEYSTORE_FILE."
        }
    }
}

android {
    namespace = "id.kor.armax"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.kor.armax"
        minSdk = 26
        targetSdk = 34
        versionCode = 11
        versionName = "0.9.0"
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("officialRelease") {
                storeFile = file(releaseStoreFile)
                // Keep PKCS12 for compatibility with the project's existing keystore.
                // If the existing key is JKS, change this only after verifying its format.
                storeType = "PKCS12"
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("officialRelease")
            }
        }
    }

    // Go programs are packaged as lib*.so and must be extracted to run.
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

// A release task must never silently fall back to the debug signing key.
tasks.configureEach {
    if (name == "preReleaseBuild") {
        dependsOn(verifyReleaseSigning)
    }
}

dependencies {
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.zxing:core:3.5.3")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
}
