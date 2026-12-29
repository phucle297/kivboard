plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

val m00JniLibs = providers.gradleProperty("m00JniLibs")
val nativeLibs = layout.buildDirectory.dir("generated/kivboard/jniLibs")
val cargoTarget = layout.buildDirectory.dir("cargo")

val standalone = providers.gradleProperty("standalone").isPresent
val bundledVietnamese = tasks.register<Sync>("bundleVietnamese") {
    from(rootProject.file("core/data")) { include("vi.txt", "vi.counts", "vi.kvt") }
    into(layout.buildDirectory.dir("generated/standaloneVietnamese"))
}

android {
    namespace = "com.kivboard.android"
    compileSdk = 36
    buildToolsVersion = "35.0.0"
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.kivboard.android"
        minSdk = 26
        targetSdk = 36
        versionCode = providers.gradleProperty("apkVersionCode").orNull?.toInt() ?: 1
        versionName = "0.1.0"
        // Dependencies ship 32-bit libraries too, but the keyboard engine is 64-bit only.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        // Without a key, users can enter their own in settings.
        val klipyKey = providers.gradleProperty("klipyApiKey").orElse(providers.environmentVariable("KLIPY_API_KEY")).getOrElse("")
        require(klipyKey.all { it.isLetterOrDigit() || it in "-_" }) { "Invalid KLIPY API key" }
        buildConfigField("String", "KLIPY_API_KEY", "\"$klipyKey\"")
        // Google Play forbids deriving SMS data through other permissions, so only sideloaded builds read SMS notifications.
        buildConfigField("boolean", "SMS_CODES", standalone.toString())
    }

    buildFeatures.buildConfig = true
    // Views are built in code on platform themes. AppCompat is only on the classpath through ML Kit.
    lint.disable += "AppCompatCustomView"
    sourceSets.getByName("main").jniLibs.srcDir(nativeLibs)
    if (standalone) {
        sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/standaloneVietnamese"))
    } else {
        dynamicFeatures += ":android:vietnamese"
    }

    if (m00JniLibs.isPresent) {
        buildTypes.getByName("debug").applicationIdSuffix = ".m00"
        sourceSets.getByName("debug") {
            manifest.srcFile("../../experiments/android-ime/AndroidManifest.xml")
            java.srcDir("../../experiments/android-ime/src")
            res.srcDir("../../experiments/android-ime/res")
            jniLibs.srcDir(rootProject.file(m00JniLibs.get()))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

val ndk = androidComponents.sdkComponents.ndkDirectory
val nativeBuilds = mapOf("x86_64" to "x86_64-linux-android", "arm64-v8a" to "aarch64-linux-android")
    .map { (abi, target) ->
        tasks.register<Exec>("buildRust$abi") {
            val output = nativeLibs.map { it.file("$abi/libkivboard_android.so") }
            inputs.files(rootProject.file("Cargo.toml"), rootProject.file("Cargo.lock"))
            inputs.files(rootProject.fileTree("core"), rootProject.fileTree("android/native"))
            inputs.property("ndkVersion", android.ndkVersion)
            outputs.file(output)
            workingDir(rootProject.projectDir)
            doFirst {
                val bin = ndk.get().asFile.resolve("toolchains/llvm/prebuilt").listFiles()!!
                    .single { it.resolve("bin").isDirectory }.resolve("bin")
                val suffix = if (System.getProperty("os.name").startsWith("Windows")) ".cmd" else ""
                val clang = bin.resolve("${target}26-clang$suffix")
                environment("CARGO_TARGET_${target.uppercase().replace('-', '_')}_LINKER", clang.absolutePath)
                commandLine(
                    "cargo", "build", "--locked", "--release", "-p", "kivboard-android",
                    "--target", target, "--target-dir", cargoTarget.get().asFile.absolutePath,
                )
            }
            doLast {
                cargoTarget.get().file("$target/release/libkivboard_android.so").asFile
                    .copyTo(output.get().asFile, overwrite = true)
            }
        }
    }

tasks.configureEach {
    if (name.startsWith("merge") && name.endsWith("JniLibFolders")) dependsOn(nativeBuilds)
}

dependencies {
    implementation("com.google.android.play:feature-delivery:2.1.0")
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.autofill:autofill:1.3.0")
    implementation("com.google.mlkit:translate:17.0.3")
    constraints {
        implementation("androidx.fragment:fragment:1.9.2") {
            because("Play Feature Delivery pulls in obsolete Fragment 1.0.0 via play-services-basement")
        }
    }
    testImplementation("junit:junit:4.13.2")
    // The Android stubs of org.json throw in unit tests.
    testImplementation("org.json:json:20250517")
}

if (standalone) tasks.named("preBuild") { dependsOn(bundledVietnamese) }
