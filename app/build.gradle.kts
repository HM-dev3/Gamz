import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "dev.obsidian.frameforge"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "dev.obsidian.frameforge"
        minSdk = 33
        targetSdk = 35
        versionCode = 17
        versionName = "1.0.0-beta.16"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    val propsFile = rootProject.file("../gamez-signing/signing.properties")
    val signingProps = Properties().apply {
        if (propsFile.exists()) {
            propsFile.inputStream().use { stream -> load(stream) }
        }
    }
    val keystorePath = System.getenv("GAMEZ_KEYSTORE_PATH")
        ?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty("storeFile").orEmpty().trim()
    val keystorePass = System.getenv("GAMEZ_STORE_PASSWORD")
        ?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty("storePassword").orEmpty().trim()
    val aliasName = System.getenv("GAMEZ_KEY_ALIAS")
        ?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty("keyAlias").orEmpty().trim()
    val aliasPass = System.getenv("GAMEZ_KEY_PASSWORD")
        ?.takeIf { it.isNotBlank() }
        ?: signingProps.getProperty("keyPassword").orEmpty().trim()
    val resolvedKeystore = if (keystorePath.isNotBlank()) file(keystorePath) else null
    val hasReleaseSigning = resolvedKeystore != null &&
        resolvedKeystore.exists() &&
        keystorePass.isNotBlank() &&
        aliasName.isNotBlank() &&
        aliasPass.isNotBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = resolvedKeystore
                storePassword = keystorePass
                keyAlias = aliasName
                keyPassword = aliasPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    sourceSets {
        getByName("debug") {
            jniLibs.srcDir("build/rustJniLibs/debug")
        }
        getByName("release") {
            jniLibs.srcDir("build/rustJniLibs/release")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val sdkDirectory = android.sdkDirectory
val ndkDirectory = android.ndkDirectory
val cargoBinDirectory = File(System.getProperty("user.home"), ".cargo/bin").absolutePath
val rustPath = listOf(System.getenv("PATH").orEmpty(), cargoBinDirectory)
    .filter { it.isNotBlank() }
    .joinToString(File.pathSeparator)

fun registerRustBuild(taskName: String, variant: String, release: Boolean) = tasks.register<Exec>(taskName) {
    group = "rust"
    description = "Builds the Rust native probe for the $variant variant"

    workingDir = rootProject.file("rust")
    val outputDirectory = file("build/rustJniLibs/$variant")
    outputs.upToDateWhen { false }
    doFirst {
        outputDirectory.deleteRecursively()
        outputDirectory.mkdirs()
    }
    commandLine(
        buildList {
            add("cargo")
            add("ndk")
            add("-t")
            add("arm64-v8a")
            add("--platform")
            add("33")
            add("-o")
            add("../app/build/rustJniLibs/$variant")
            add("build")
            add("--lib")
            if (release) {
                add("--release")
            }
        }
    )
    environment("PATH", rustPath)
    environment("ANDROID_HOME", sdkDirectory.absolutePath)
    environment("ANDROID_SDK_ROOT", sdkDirectory.absolutePath)
    environment("ANDROID_NDK_HOME", ndkDirectory.absolutePath)
    inputs.dir(rootProject.file("rust/src"))
    inputs.dir(rootProject.file("rust/shaders"))
    inputs.dir(rootProject.file("rust/third_party"))
    inputs.file(rootProject.file("rust/build.rs"))
    inputs.file(rootProject.file("rust/Cargo.toml"))
    outputs.dir(outputDirectory)
}

val buildRustDebug = registerRustBuild("buildRustDebug", "debug", false)
val buildRustRelease = registerRustBuild("buildRustRelease", "release", true)

tasks.matching { it.name == "mergeDebugJniLibFolders" }.configureEach {
    dependsOn(buildRustDebug)
}

tasks.matching { it.name == "mergeReleaseJniLibFolders" }.configureEach {
    dependsOn(buildRustRelease)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-performance:1.0.0")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.conscrypt:conscrypt-android:2.5.3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

val prepareLsfgPerfAssets = tasks.register("prepareLsfgPerfAssets") {
    group = "rust"
    description = "Extracts bundled LSFG 3.1P PERF shader assets from the local Lossless.dll when present"

    doLast {
        val assetDir = file("src/main/assets/lsfg_perf")
        val required = listOf(
            "fp16_spv/beta4.spv",
            "fp16_spv/delta9.spv",
            "fp32_spv/beta4.spv",
            "fp32_spv/delta9.spv"
        )
        val complete = File(assetDir, "manifest.txt").exists() &&
            required.all { File(assetDir, it).exists() }
        if (complete) {
            println("LSFG 3.1P PERF assets already extracted; preserving")
            return@doLast
        }
        val dll = rootProject.file("LOSSLESS/Lossless.dll")
        if (!dll.exists()) {
            println("Optional runtime shader assets not present; building HUD/compositor without bundled shaders")
            return@doLast
        }
        val os = org.gradle.internal.os.OperatingSystem.current()
        val hostTarget = when {
            os.isWindows -> "x86_64-pc-windows-msvc"
            os.isMacOsX && System.getProperty("os.arch") == "aarch64" -> "aarch64-apple-darwin"
            os.isMacOsX -> "x86_64-apple-darwin"
            else -> "x86_64-unknown-linux-gnu"
        }
        val result = providers.exec {
            workingDir = rootProject.file("rust")
            environment("PATH", rustPath)
            commandLine(
                "cargo",
                "run",
                "--release",
                "--target",
                hostTarget,
                "--bin",
                "extract_lsfg_perf",
                "--",
                dll.absolutePath,
                assetDir.absolutePath
            )
        }.result.get()
        if (result.exitValue != 0) {
            throw GradleException("Failed to extract LSFG 3.1P PERF assets from local Lossless.dll")
        }
    }
}

tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(prepareLsfgPerfAssets)
}
