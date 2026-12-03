pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android (распознавание фото) публикуется только на JitPack.
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "MoyashkolaWatch"

include(":app")
include(":wear")
include(":shared")
