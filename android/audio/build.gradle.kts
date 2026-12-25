plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "sk.riviatech.tuner.audio"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    ndkVersion = "28.2.13676358"

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // No 32-bit x86: only old emulators use it.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        externalNativeBuild {
            cmake { arguments += "-DANDROID_STL=c++_shared" }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            // core/ needs 3.25; the SDK default is older.
            version = "3.31.6"
        }
    }

    buildFeatures { prefab = true }

    // CI: `gradlew :audio:api36DebugAndroidTest` downloads and runs its own emulator.
    testOptions.managedDevices.localDevices.create("api36") {
        device = "Pixel 9"
        apiLevel = 36
        systemImageSource = "aosp-atd"
    }
}

kotlin {
    jvmToolchain(21)
    explicitApi()
    compilerOptions { allWarningsAsErrors = true }
}

dependencies {
    api(project(":core"))
    implementation(libs.oboe)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
