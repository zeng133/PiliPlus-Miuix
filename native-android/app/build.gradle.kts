import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipInputStream

plugins {
    id("com.android.application")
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
        versionCode = 1
        versionName = "0.2.0-native"
        vectorDrawables.useSupportLibrary = true
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DMPV_LIB_DIR=${layout.buildDirectory.dir("generated/mpvJniLibs").get().asFile.absolutePath}",
                )
            }
        }
    }

    buildTypes {
        release {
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

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    packaging {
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

val mpvNativeArchiveUrl =
    "https://github.com/My-Responsitories/libmpv-android-video-build/releases/download/20260930/default-arm64-v8a.jar"
val mpvNativeArchiveSha256 =
    "f6e11847ae1b7f3c55706881067d34cd119b3ab96f320688dbafc896f14968b1"
val generatedMpvJniDir = layout.buildDirectory.dir("generated/mpvJniLibs")

val prepareOriginalMpvNative by tasks.registering {
    outputs.dir(generatedMpvJniDir)
    doLast {
        val outputDir = generatedMpvJniDir.get().asFile
        val abiDir = outputDir.resolve("arm64-v8a")
        outputDir.deleteRecursively()
        abiDir.mkdirs()

        val archiveBytes = URL(mpvNativeArchiveUrl).openStream().use { it.readBytes() }
        val actualSha256 = MessageDigest.getInstance("SHA-256")
            .digest(archiveBytes)
            .joinToString("") { "%02x".format(it) }
        check(actualSha256 == mpvNativeArchiveSha256) {
            "Original PiliPlus MPV native archive SHA-256 mismatch: $actualSha256"
        }

        var extractedMpv = false
        ZipInputStream(archiveBytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val prefix = "lib/arm64-v8a/"
                if (!entry.isDirectory && entry.name.startsWith(prefix)) {
                    val relativePath = entry.name.removePrefix(prefix)
                    require(relativePath.isNotBlank() && !relativePath.contains("..")) {
                        "Unsafe path in MPV native archive: ${entry.name}"
                    }
                    val target = abiDir.resolve(relativePath)
                    target.parentFile.mkdirs()
                    target.outputStream().use { output -> zip.copyTo(output) }
                    if (relativePath == "libmpv.so") extractedMpv = true
                }
                zip.closeEntry()
            }
        }
        check(extractedMpv) { "Original PiliPlus MPV archive did not contain libmpv.so" }
        println("Prepared original PiliPlus arm64 MPV native libraries in $abiDir")
    }
}

android.sourceSets.getByName("main").jniLibs.srcDir(generatedMpvJniDir.get().asFile)

tasks.named("preBuild") {
    dependsOn(prepareOriginalMpvNative)
}
tasks.configureEach {
    if (name.startsWith("configureCMake") || name.startsWith("buildCMake")) {
        dependsOn(prepareOriginalMpvNative)
    }
}

dependencies {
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
