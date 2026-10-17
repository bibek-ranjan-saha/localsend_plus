plugins {
    alias(libs.plugins.android.application)
    // kotlin.compose is the correct single Kotlin plugin for Kotlin 2.x + Compose.
    // Do NOT apply kotlin.android alongside it — they conflict in Kotlin 2.x.
    alias(libs.plugins.kotlin.compose)
    // KSP for Room annotation processing only (Hilt removed — not needed for this app size)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.crazylabs.localsendplus"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.crazylabs.localsendplus"
        // minSdk 24 = Android 7.0. Required by androidx.appfunctions (API 36+),
        // and covers every Android TV in practice (TV boxes on 6.0 are extinct).
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    androidResources {
        localeFilters += listOf(
            "ar","be","bn","ca","cs","da","de","el","en","es","et","fa","fi","fr",
            "gl","he","hi","hr","hu","id","it","ja","ko","lt","lv","mk","ms","nl",
            "nb","pl","pt","pt-rBR","ro","ru","sk","sl","sr","sv","th","tr","uk",
            "vi","zh-rCN","zh-rTW"
        )
    }



    buildTypes {
        debug { isDebuggable = true }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // kotlin.compose in Kotlin 2.x exposes the kotlin{} block instead of kotlinOptions{}
    kotlin { jvmToolchain(11) }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)

    // Compose BOM + UI
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)

    // TV Compose
    implementation(libs.androidx.tv.foundation)
    implementation(libs.tv.material)

    // Lifecycle + Activity (no Navigation/ViewModel: the app uses a tiny
    // hand-rolled back stack, which is cheaper on old TV hardware)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    // Coroutines
    implementation(libs.kotlinx.coroutines.android)

    // JSON parsing (Moshi — codegen, no kotlin-reflect to keep the APK small)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)

    // HTTP (LocalSend protocol client + subnet scan)
    implementation(libs.okhttp)

    // AppFunctions (Google Assistant / on-device AI agents, API 36+)
    implementation(libs.androidx.appfunctions)
    ksp(libs.androidx.appfunctions.compiler)

    // Debug tools
    debugImplementation(libs.androidx.compose.ui.tooling)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}

ksp {
    // Bundles all @AppFunction metadata into a single assets XML for the agent.
    arg("appfunctions:aggregateAppFunctions", "true")
}