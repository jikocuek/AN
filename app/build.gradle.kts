plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.antigravity.chat"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.antigravity.chat"
        minSdk = 24
        targetSdk = 34
        versionCode = 4
        versionName = "3.1.0"
    }

    // Kunci tetap: semua build punya tanda tangan sama (bisa saling menimpa).
    signingConfigs {
        create("antigravity") {
            storeFile = rootProject.file("keystore/orbit.jks")
            storePassword = "orbitcode123"
            keyAlias = "orbit"
            keyPassword = "orbitcode123"
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("antigravity")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("antigravity")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}
