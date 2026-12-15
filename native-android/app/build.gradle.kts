plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.piliplus.nativeapp"
    compileSdk = 37
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "com.example.piliplus.nativeapp"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.3.0-flutter-player"
        vectorDrawables.useSupportLibrary = true
        ndk {
            // Flutter AOT and the original PiliPlus media_kit build both
            // provide arm64-v8a binaries in this native-only target.
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildTypes {
        release {
            // CI test builds must be installable without private signing secrets.
            // This debug certificate is only for testing, not production release.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs {
            // Compress native libraries inside the downloaded APK to meet the
            // APK size budget. Android extracts them at install time because
            // minSdk is 26; the installed app still loads the normal .so files.
            useLegacyPackaging = true

            // Khronos validation is a large developer diagnostic layer; the
            // production player only needs the system Vulkan implementation.
            excludes += setOf("**/libVkLayer_khronos_validation.so")
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation(project(":flutter"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("top.yukonga.miuix.kmp:miuix-ui-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-icons-android:0.9.4")
    implementation("top.yukonga.miuix.kmp:miuix-nav:0.9.4")
}
