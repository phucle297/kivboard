# Android prediction benchmark

Build from the repository root on Linux with the project's Android and Rust toolchains.
The lab APK is for testing only. It packages both engines and Vietnamese assets
in one debug application with a separate application ID.

```sh
set -eu
lab=$(mktemp -d)
mkdir "$lab/old" "$lab/new"
git archive 5019f25 | tar -xC "$lab/old"
git archive c08e3ea | tar -xC "$lab/new"
(
  cd "$lab/old"
  sed -i 's/Java_com_kivboard_android_KivBoardIme_/Java_com_kivboard_android_BaseEngine_/g' android/native/src/lib.rs
  chmod +x gradlew
  ./gradlew :android:app:buildRustarm64-v8a :android:app:buildRustx86_64
)
python3 tools/device-bench/stage.py "$lab"
cd "$lab/new"
chmod +x gradlew
./gradlew :android:app:assembleDebug
echo "$PWD/android/app/build/outputs/apk/debug/app-debug.apk"
```

Run Smoke test first. Verify both A and B appear, then run A B B A
without rotating or leaving the app. Each engine runs in its own process.
Each full round warms up on 2,048 contexts, samples process PSS and native
heap, then times 131,072 next-word calls and 393,216 completion calls over
32 repeating Vietnamese and English examples. B reuses predictions during
completion. Timings include JNI and exclude rendering and personal learning.
PSS includes the benchmark buffers. CPU time covers the worker thread.
Battery readings are whole-device net changes. Charging, unavailable counters
and coarse readings prevent reliable attribution to the keyboard.

## Emulator sanity check

Android 16, x86_64. A is 5019f25 and B is c08e3ea.

| Engine | PSS MiB | Native MiB | Next p50/p95 µs | Completion p50/p95 µs | CPU ms | Wall ms |
|---|---:|---:|---:|---:|---:|---:|
| A | 78.2 | 56.0 | 44.1/83.4 | 36.3/95.9 | 23966.4 | 24284 |
| B | 56.3 | 33.0 | 13.0/21.1 | 5.9/10.5 | 4908.5 | 4971 |
| B | 60.8 | 38.1 | 13.0/21.4 | 6.0/10.7 | 4840.9 | 4926 |
| A | 78.3 | 56.0 | 42.3/72.7 | 36.0/87.9 | 22671.6 | 22895 |

All four rounds reported charging, zero charge change and unavailable energy.
The sample Search field produced “Tiếng việt xíuuu” from “tieengs vieetj xiusuu”.
Verify separately in the actual Shopee VN search field with the Vietnamese
keyboard selected. Use only synthetic input on shared devices. Restore the
original keyboard and uninstall KivLab after testing.
