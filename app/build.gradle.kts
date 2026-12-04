plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.rhf.os"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.rhf.os"
        minSdk = 26
        // targetSdk 28 disengaja: Android 10+ melarang exec dari direktori data app
        // untuk app dengan targetSdk >= 29. proot dan loader-nya dieksekusi dari filesDir.
        targetSdk = 28
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // APK release ditandatangani dengan kunci debug supaya bisa dipasang (sideload).
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    sourceSets.getByName("main").assets.srcDir("../linux/assets")

    lint {
        // targetSdk 28 memicu ExpiredTargetSdkVersion; ini keputusan sadar (lihat atas).
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
