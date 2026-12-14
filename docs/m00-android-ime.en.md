# M00: Rust bridge and Android IME

[Tiếng Việt](m00-android-ime.md) · [Roadmap](roadmap.en.md)

The M00 checks and results below apply to revision `0a15885`. The probe on the current branch uses the [M02 contract](m02-shared-core.en.md); the build and install commands still apply.

The experiment checks the path `Rust → JNI → Kotlin → InputConnection → EditText`. Rust takes only a sample index and returns a fixture; it receives no editor content or field metadata. The IME calls `setComposingText` and `commitText` from Kotlin. The probe APK uses `com.kivboard.android.m00`, requires an opt-in debug build, and is absent from the default and release APKs.

## Build and install

On Linux x86_64, use the tools from the [README](../README.en.md), plus `rustup`, Android Platform-Tools, and the NDK (`sdkmanager 'ndk;28.2.13676358'`). Use `ABI=x86_64` for an emulator or `ABI=arm64-v8a` for an ARM64 device. Run from the repo root with one ADB test device connected.

```sh
ABI=x86_64
case "$ABI" in
  x86_64) TARGET=x86_64-linux-android ;;
  arm64-v8a) TARGET=aarch64-linux-android ;;
esac
NDK_BIN="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/linux-x86_64/bin"
rustup target add "$TARGET"
CARGO_TARGET_DIR="$PWD/target/m00" cargo build --locked --release \
  --manifest-path experiments/android-ime/native/Cargo.toml --target "$TARGET" \
  --config "target.$TARGET.linker='$NDK_BIN/${TARGET}26-clang'"
install -D "target/m00/$TARGET/release/libkivboard_m00.so" \
  "target/m00/jniLibs/$ABI/libkivboard_m00.so"
./gradlew -Pm00JniLibs=target/m00/jniLibs :android:app:assembleDebug
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb shell ime enable com.kivboard.android.m00/.ProbeIme
adb shell ime set com.kivboard.android.m00/.ProbeIme
adb shell am start -n com.kivboard.android.m00/.ProbeEditor
```

## Check on Android

Use dummy text only. The test editor runs in a separate process from the IME. After each action, tap **Inspect ordinary text** to read the composing range in UTF-16 code units:

| Action | Expected result starting with an empty field |
| --- | --- |
| Open **Ordinary text** and tap **Compose** | `Tiếng` appears with two combining marks and range `0..7`. |
| Tap **Replace** | `Tiếng Việt 🚀` replaces the previous text, with range `0..13`. The emoji takes two UTF-16 code units. |
| Tap **Commit** | The text stays unchanged without duplication, and the range becomes `-1..-1`. |
| Tap **Compose** again, then switch to **Password (dummy only)** | All three buttons are disabled and the password stays empty. Back in the ordinary field, only **Compose** is enabled and the old composing span is gone. |

When done, uninstall with `adb uninstall com.kivboard.android.m00` and reselect your usual keyboard if needed. An independent app on the emulator can help catch differences from the sample `EditText`. The [roadmap](roadmap.en.md) does not require a physical device for M00. Record the revision, model, Android version, ABI, and result for each step when testing physical devices in the release phase.

## Android 15 results

The API 35 x86_64 emulator received both Unicode strings and reported ranges `0..7`, `0..13`, and `-1..-1`. After switching from an active composition to the password field, it stayed empty when all three controls were tapped. Back in the ordinary field, tapping where Commit sits did not reinsert the previous text. The ARM64 library was built and packaged but has not run on a physical device.

## Limits and next steps

This one-way sample bridge does not define the input contract. See the [M00 research findings](m00-android-research.en.md) for the Kotlin–Rust boundary, data distribution conditions, and measurement plan. Physical-device latency has not been measured.
