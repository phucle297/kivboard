# KivBoard

[Tiếng Việt](README.md)

KivBoard is a Vietnamese-first keyboard project, starting with Android. The repository is at the foundation stage: the default debug APK builds, but it does not register a system keyboard or open from the launcher.

- [`android/app/`](android/app/) contains the Android app (Kotlin), where the IME and keyboard UI will live.
- [`core/`](core/) is the Rust crate for shared input logic. It builds independently and is not yet embedded in Android or iOS.
- The [roadmap](docs/roadmap.en.md) tracks milestones and acceptance gates.
- The [M00 experiment](docs/m00-android-ime.en.md) shows how to build a separate debug APK to try Rust and the Android IME.

## Build and check

Install JDK 17, Android SDK Platform 36, Build-Tools 35.0.0, and Rust 1.93 or newer. Point `JAVA_HOME` and `ANDROID_HOME` at the JDK and SDK. Use the Gradle Wrapper at the repo root; no separate Gradle installation is needed.

```sh
./gradlew :android:app:assembleDebug :android:app:lintDebug :android:app:testDebugUnitTest
cargo test --workspace --locked
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`. GitLab CI runs both command groups; there is no release job yet.
