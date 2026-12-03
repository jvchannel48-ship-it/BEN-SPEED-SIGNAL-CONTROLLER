plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.benspeed.signalcontroller"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.benspeed.signalcontroller"
        minSdk = 23
        targetSdk = 35
        versionCode = (project.findProperty("versionCode") as String? ?: "3").toInt()
        versionName = "1.0.$versionCode"
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
}