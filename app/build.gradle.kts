plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.nea1971.gridpilot"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.nea1971.gridpilot"
        minSdk = 29
        targetSdk = 35
        versionCode = 14
        versionName = "0.9.4"
    }

    // Zwei Ausgaben: "standard" mit Benachrichtigungs-Plaketten, "lite" ohne
    // (ohne Zugriff auf Benachrichtigungen, damit Play Protect die Installation nicht sperrt)
    flavorDimensions += "edition"
    productFlavors {
        create("standard") {
            dimension = "edition"
            buildConfigField("boolean", "BADGES", "true")
        }
        create("lite") {
            dimension = "edition"
            buildConfigField("boolean", "BADGES", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    // F-Droid: keine von Google verschlüsselten Abhängigkeits-Infos in APK/AAB
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
}
