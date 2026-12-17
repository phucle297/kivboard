plugins {
    id("com.android.dynamic-feature") version "8.13.2"
}

val dictionaryAssets = layout.buildDirectory.dir("generated/dictionaryAssets")
val copyDictionary by tasks.registering(Sync::class) {
    from(rootProject.file("core/data/vi.txt"))
    from(rootProject.file("core/data/vi.counts"))
    from(rootProject.file("core/data/vi.kvt"))
    into(dictionaryAssets)
}

android {
    namespace = "com.kivboard.android.vietnamese"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    sourceSets.getByName("main").assets.srcDir(dictionaryAssets)
}

tasks.named("preBuild") { dependsOn(copyDictionary) }

dependencies { implementation(project(":android:app")) }
