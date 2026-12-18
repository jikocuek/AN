plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.orbit.code"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.orbit.code"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "2.0.0"
    }

    // Kunci tetap: semua build punya tanda tangan sama (bisa saling menimpa).
    signingConfigs {
        create("orbit") {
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
            signingConfig = signingConfigs.getByName("orbit")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("orbit")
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
