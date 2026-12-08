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
val releaseVersionCode = providers.gradleProperty("auralisVersionCode").orElse("1").get().toInt()
val releaseVersionName = providers.gradleProperty("auralisVersionName").orElse("4.0.3").get()

android {
    namespace = "com.ignitrondev.auralis"

    androidResources {
        noCompress += listOf("tflite", "binarypb")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        create("release") {
            if (!releaseStoreFile.isNullOrBlank()) {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.ignitrondev.auralis"
        versionCode = releaseVersionCode
        versionName = releaseVersionName

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // Debug builds install next to the release app, so a release install (and its sign-in)
        // never has to be removed to try a development build.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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
    implementation(projects.provider.rustcore)
    implementation(projects.provider.youtube)
    implementation(projects.provider.botguard)
    implementation(projects.core.ui)
    implementation(projects.feature.browse)
    implementation(projects.feature.camera)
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

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // Pinned: the 3.5.0 pulled in by ui-test-junit4 calls InputManager.getInstance, which is gone on Android 17.
    androidTestImplementation(libs.androidx.test.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
