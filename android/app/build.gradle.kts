plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Phase and build number come from CI (.github/workflows/android.yml); local builds are build 0.
val phase = System.getenv("HORIZON_MOBILE_PHASE") ?: "01"
val build = System.getenv("HORIZON_MOBILE_BUILD")?.toIntOrNull() ?: 0
val keystore = System.getenv("HORIZON_MOBILE_KEYSTORE")?.takeIf { it.isNotBlank() }?.let(::file)
val signed = keystore != null && keystore.exists()

// The repository root holds the Cargo workspace; this project is android/ inside it.
val repoRoot = rootProject.projectDir.parentFile
val rustJniLibs = layout.buildDirectory.dir("rustJniLibs")
// Players get arm64 only. `-Phorizon.extraAbis=x86_64` adds ABIs for local emulator checks, and
// `-Phorizon.abis=x86_64` replaces the list, to skip the arm64 game build (docs/android.md).
val abis = (findProperty("horizon.abis") as String?)?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
    ?: listOf("arm64-v8a") +
    (findProperty("horizon.extraAbis") as String?).orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }

android {
    namespace = "dev.horizon.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.horizon.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("HORIZON_MOBILE_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = "0.1.0-p$phase.b$build" + if (signed) "" else "-devsigned"
        ndk { abiFilters += abis }
    }

    signingConfigs {
        if (signed) {
            create("release") {
                storeFile = keystore
                storePassword = System.getenv("HORIZON_MOBILE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("HORIZON_MOBILE_KEY_ALIAS")
                keyPassword = System.getenv("HORIZON_MOBILE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the release key a release build still installs, signed with the debug key and named -devsigned.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    sourceSets["main"].jniLibs.srcDir(rustJniLibs)
    // The game library is hundreds of MB of code: store it compressed in the APK (about a third of the size to
    // download) and let the installer extract it, instead of the default uncompressed, page-aligned copy.
    packaging { jniLibs { useLegacyPackaging = true } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// Cargo profile for the native libraries: `fast` (thin codegen, quick link) unless -Phorizon.rustProfile=release.
val rustProfile = (project.findProperty("horizon.rustProfile") as String?) ?: "fast"

// Builds libhorizon_mobile.so (the launcher's core) and libhorizon_mobile_game.so (the game) per ABI with cargo-ndk
// (needs ANDROID_NDK_HOME) into build/rustJniLibs/<abi>. Cargo tracks what changed, so the task always runs.
val cargoBuild by tasks.registering(Exec::class) {
    description = "Builds the Rust core (crates/horizon-mobile) and game (crates/horizon-mobile-game)."
    workingDir = repoRoot
    outputs.upToDateWhen { false }
    outputs.dir(rustJniLibs)
    commandLine(
        listOf("cargo", "ndk") + abis.flatMap { listOf("-t", it) } + listOf(
            "--platform", "26", "-o", rustJniLibs.get().asFile.absolutePath,
            "build", "--profile", rustProfile, "-p", "horizon-mobile", "-p", "horizon-mobile-game",
        ),
    )
}
tasks.named("preBuild") { dependsOn(cargoBuild) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
}
