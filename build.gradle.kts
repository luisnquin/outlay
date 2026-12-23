plugins {
    id("com.android.application") version "9.4.1"
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.20"
}

android {
    namespace = "com.luisnquin.outlay"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.luisnquin.outlay"
        minSdk = 29
        targetSdk = 37
        versionCode = 15
        versionName = "0.11.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }

    sourceSets["main"].assets.directories +=
        checkNotNull(System.getenv("OUTLAY_ICONS")) { "OUTLAY_ICONS is unset: build inside `nix develop`" }
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
