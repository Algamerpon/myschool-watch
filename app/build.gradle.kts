plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "ru.mojashkola.watch"
    compileSdk = 34

    defaultConfig {
        applicationId = "ru.mojashkola.watch"
        minSdk = 26
        targetSdk = 34
        versionCode = 5
        versionName = "1.2.0"

        // Автообновление через GitHub Releases: приложение скачивает свой APK
        // из последнего релиза.
        buildConfigField("String", "UPDATE_APK", "\"app-release.apk\"")

        ndk {
            // Распознавание фото нужно только телефону и эмулятору:
            // старый 32-битный x86 в APK не тянем.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            // Для GitHub-релиза подписываем debug-ключом.
            // Для магазина замените на собственный keystore.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":shared"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")

    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    implementation("com.google.android.gms:play-services-wearable:18.2.0")

    // Распознавание расписания с фото (Tesseract).
    // Русский язык лежит в src/main/assets/tessdata/rus.traineddata.
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
