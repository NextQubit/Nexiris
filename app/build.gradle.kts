import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.nextqubit.nexiris"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.nextqubit.nexiris"
        minSdk = 29
        targetSdk = 36
        versionCode = 10
        versionName = "0.6.3"
    }

    // A fixed key, supplied by CI from repository secrets, so each new APK installs over
    // the previous one. Without it the build falls back to the machine's own debug key.
    val keystorePath = System.getenv("NEXIRIS_KEYSTORE")
    signingConfigs {
        if (keystorePath != null && file(keystorePath).exists()) {
            create("stable") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("NEXIRIS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NEXIRIS_KEY_ALIAS")
                keyPassword = System.getenv("NEXIRIS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("stable")?.let { signingConfig = it }
        }
        // The APK you install: not debuggable, so `adb run-as` can't read the database.
        release {
            signingConfigs.findByName("stable")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    // Gemini Nano on the phone (AICore), for sorting reels keywords miss. Runs on-device only.
    implementation(libs.mlkit.genai.prompt)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}
