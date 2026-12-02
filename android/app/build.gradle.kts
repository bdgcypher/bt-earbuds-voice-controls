plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.ebc"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.ebc"
        minSdk = 31
        targetSdk = 34
        versionCode = 4
        versionName = "0.0.4"
    }

    // The grammar lives at the repo root: one file shared with the desktop client.
    sourceSets["main"].assets.srcDir("../../spec")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // Offline speech recognition. AAR from Maven Central, JNA-only transitive dependency.
    implementation("com.alphacephei:vosk-android:0.3.47")

    testImplementation("junit:junit:4.13.2")
}
