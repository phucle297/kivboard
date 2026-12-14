plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

val m00JniLibs = providers.gradleProperty("m00JniLibs")

android {
    namespace = "com.kivboard.android"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.kivboard.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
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
