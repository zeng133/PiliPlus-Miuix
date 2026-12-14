pluginManagement {
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                // Resolve the implementation artifact directly from Maven
                // Central instead of relying on the Plugin Portal marker.
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        val storageUrl = System.getenv("FLUTTER_STORAGE_BASE_URL") ?: "https://storage.googleapis.com"
        maven("$storageUrl/download.flutter.io")
    }
}

rootProject.name = "PiliPlusNative"
include(":app")
val flutterModuleSettings = File(settingsDir.parentFile, "flutter-player/.android/include_flutter.groovy")
check(flutterModuleSettings.isFile) {
    "Flutter module was not generated. Run flutter create --template=module in flutter-player before Gradle."
}
apply(from = flutterModuleSettings)
