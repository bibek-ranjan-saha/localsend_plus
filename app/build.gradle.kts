import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    // kotlin.compose is the correct single Kotlin plugin for Kotlin 2.x + Compose.
    // Do NOT apply kotlin.android alongside it — they conflict in Kotlin 2.x.
    alias(libs.plugins.kotlin.compose)
    // KSP for Room annotation processing only (Hilt removed — not needed for this app size)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.firebase.performance)
}

// Keep signing secrets outside source control in the root keystore.properties file.
val releaseSigningProperties = Properties().apply {
    val signingFile = rootProject.file("keystore.properties")
    if (signingFile.exists()) signingFile.inputStream().use { load(it) }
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
        versionCode = 10
        versionName = "1.4.1"
    }

    /**
     * Two artifacts from one codebase:
     *
     *  - `mobile`: the universal phone/tablet/TV bundle. `android.software.leanback`
     *    stays `required="false"` so Play accepts it on mobile tracks.
     *  - `tv`: a dedicated Android TV artifact. `android.software.leanback` is
     *    `required="true"` (only allowed in a TV-only track), only the
     *    LEANBACK_LAUNCHER entry is declared, and mobile-only code (touch
     *    gestures, Quick Settings tiles) is not compiled into the variant.
     *
     * Play requires every uploaded artifact to carry a unique versionCode, so
     * the TV flavor gets a +1000 offset to keep its versionCode ahead of the
     * mobile track without changing `defaultConfig.versionCode`.
     */
    flavorDimensions += "formFactor"
    productFlavors {
        create("mobile") {
            dimension = "formFactor"
            buildConfigField("boolean", "IS_TV", "false")
        }
        create("tv") {
            dimension = "formFactor"
            buildConfigField("boolean", "IS_TV", "true")
            versionCode = (defaultConfig.versionCode ?: 0) + 1_000
            versionNameSuffix = "-tv"
        }
    }

    androidResources {
        localeFilters += listOf(
            "ar","be","bn","ca","cs","da","de","el","en","es","et","fa","fi","fr",
            "gl","he","hi","hr","hu","id","it","ja","ko","lt","lv","mk","ms","nl",
            "nb","pl","pt","pt-rBR","ro","ru","sk","sl","sr","sv","th","tr","uk",
            "vi","zh-rCN","zh-rTW"
        )
    }
    signingConfigs {
        create("release") {
            val storePath = releaseSigningProperties.getProperty("storeFile")
            if (!storePath.isNullOrBlank()) storeFile = rootProject.file(storePath)
            storePassword = releaseSigningProperties.getProperty("storePassword")
            keyAlias = releaseSigningProperties.getProperty("keyAlias")
            keyPassword = releaseSigningProperties.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { isDebuggable = true }
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                // Bundle native debug symbols (e.g. from Firebase/Crashlytics)
                // inside the App Bundle. Without this Play Console reports that
                // the release has no debug symbols and native crashes cannot be
                // symbolicated.
                debugSymbolLevel = "FULL"
            }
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

    packaging {
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/*.kotlin_module",
                "META-INF/*.version",
                "META-INF/INDEX.LIST",
                "DebugProbesKt.bin",
            )
        }
    }

    // Upload the R8 mapping file and native symbols to Crashlytics so its stack
    // traces are deobfuscated. Defaults are not always enabled for native symbols.
    firebaseCrashlytics {
        mappingFileUploadEnabled = true
        nativeSymbolUploadEnabled = true
    }
}

dependencies {
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.perf)
    implementation(libs.firebase.analytics)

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

    // SFTP (remote file browsing and transfers)
    implementation(libs.jsch)

    // In-app local media playback with embedded audio/subtitle track support.
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)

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

// Play Console does not read mapping.txt from inside the App Bundle: the
// deobfuscation file has to be uploaded separately. Stage a copy in a stable
// location so the release process can pick it up.
//
// One flavor at a time, because each variant has its own mapping file:
//   mobile -> outputs/play/mobileRelease/mapping.txt
//   tv     -> outputs/play/tvRelease/mapping.txt
listOf("mobile", "tv").forEach { flavor ->
    val cap = flavor.replaceFirstChar { it.uppercase() }
    tasks.register<Copy>("copy${cap}ReleaseMapping") {
        group = "build"
        description = "Stages the R8 mapping file for the $flavor release for upload to Play Console."
        dependsOn("minify${cap}ReleaseWithR8")
        from(layout.buildDirectory.file("outputs/mapping/${flavor}Release/mapping.txt"))
        into(layout.buildDirectory.dir("outputs/play/${flavor}Release"))
    }

    // Always stage the mapping alongside a Play-ready bundle, so the
    // deobfuscation file cannot be forgotten during a release.
    tasks.matching { it.name == "bundle${cap}Release" }.configureEach {
        finalizedBy("copy${cap}ReleaseMapping")
    }
}
