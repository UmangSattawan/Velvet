plugins {
    alias(libs.plugins.auralis.android.application)
    alias(libs.plugins.auralis.android.compose)
    alias(libs.plugins.auralis.hilt)
}

val releaseStoreFile = providers.gradleProperty("auralisReleaseStoreFile")
    .orElse(providers.environmentVariable("ANDROID_KEYSTORE_PATH"))
    .orNull
val releaseStorePassword = providers.gradleProperty("auralisReleaseStorePassword")
    .orElse(providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD"))
    .orNull
val releaseKeyAlias = providers.gradleProperty("auralisReleaseKeyAlias")
    .orElse(providers.environmentVariable("ANDROID_KEY_ALIAS"))
    .orNull
val releaseKeyPassword = providers.gradleProperty("auralisReleaseKeyPassword")
    .orElse(providers.environmentVariable("ANDROID_KEY_PASSWORD"))
    .orNull
val releaseVersionCode = providers.gradleProperty("auralisVersionCode").orElse("5").get().toInt()
val releaseVersionName = providers.gradleProperty("auralisVersionName").orElse("1.0.4").get()

android {
    namespace = "com.ignitrondev.umangsattawan"

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (!releaseStoreFile.isNullOrBlank()) {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            } else {
                storeFile = file("${rootDir}/debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    defaultConfig {
        applicationId = "com.umang.velvet"
        versionCode = releaseVersionCode
        versionName = releaseVersionName

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("en")
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/*.version",
                "/META-INF/INDEX.LIST",
                "/META-INF/CHANGES",
                "/META-INF/README.md",
                "/META-INF/com/android/build/gradle/**",
                "kotlin-tooling-metadata.json",
                "DebugProbesKt.bin",
                "**/*.proto",
            )
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
}

dependencies {
    implementation(projects.core.auth)
    implementation(projects.core.designsystem)
    implementation(projects.data)
    implementation(projects.playback)
    implementation(projects.provider.youtube)
    implementation(projects.provider.botguard)
    implementation(projects.core.ui)
    implementation(projects.feature.browse)
    implementation(projects.feature.home)
    implementation(projects.feature.player)
    implementation(projects.feature.library)
    implementation(projects.feature.search)
    implementation(projects.feature.settings)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Pinned: the 3.5.0 pulled in by ui-test-junit4 calls InputManager.getInstance, which is gone on Android 17.
    androidTestImplementation(libs.androidx.test.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
