# Android prediction benchmark

Build from the repository root on Linux with the project's Android and Rust toolchains.
The lab APK is for testing only. It packages both engines and Vietnamese assets
in one debug application with a separate application ID.

```sh
set -eu
lab=$(mktemp -d)
mkdir "$lab/old" "$lab/new"
git archive 5019f25 | tar -xC "$lab/old"
git archive HEAD | tar -xC "$lab/new"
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

## Sample editor timing

Use the lab IME in the lab app. Type synthetic input with individual taps.
The instrumented keyboard records the Android ACTION_UP timestamp. The first
subsequent draw of the changed, focused sample field consumes it. The display
summarizes the last 256 samples within one second. Multiple edits before a
frame can merge. This measures time through the editor draw callback, without
display scanout, network delay or finger hold time. It cannot time other apps
or the separately installed KivBoard IME. The probe keeps no key values.

Android 16 x86_64 emulator, software graphics, 2026-12-17. In Search,
Search URI and Filter, tapping `tieengs vieetj xiusuu` followed by two
backspaces left `Tiếng việt xíu` in Search and `tiếng việt xíu` in both
restricted fields. Across 69 taps the probe recorded 65 samples, p50 64 ms
and p95 119 ms. No previous UI baseline is available. In a separate check
the installed standalone IME offered `Test` alongside `Tét` and produced
`Test tiếng việt` without showing `vieetj` as an English word.
These are sample fields. Shopee VN was not installed.

Rapid typing immediately after switching IMEs occasionally left only the
last part of the word in the composing bar. Repeated input after the switch
settled worked in Normal and Search. This transition needs further testing.

### Android 16 emulator, conversation update

Smoke passed, then the same x86_64 AVD ran ABBA. A is 5019f25. B includes
the new Vietnamese weights and ranking, before deduplicating the embedded
English counts. This comparison measures both loaded engines separately.
It does not isolate first-use loading or compare against c08e3ea.

| Round | PSS MiB | Native MiB | Next p50/p95 µs | Completion p50/p95 µs | CPU ms | Wall ms |
|---|---:|---:|---:|---:|---:|---:|
| A1 | 79.2 | 56.0 | 42.8/76.5 | 35.7/89.0 | 23344.6 | 23541 |
| B1 | 59.5 | 37.9 | 13.2/27.6 | 5.7/11.6 | 4965.3 | 5047 |
| B2 | 59.9 | 38.1 | 13.4/32.0 | 5.8/12.6 | 5192.8 | 5278 |
| A2 | 77.9 | 56.0 | 45.1/88.2 | 36.8/98.5 | 24363.2 | 24580 |

All rounds reported charging, zero charge change and unavailable energy.

## Galaxy S25 Edge, Hanoi, Tiny VI/EN update

2026-12-17, Samsung Remote Test Lab SM-S937B-VN6, Android 16 (API 36),
One UI 8.0, portrait. Both engines passed Smoke in KivLab-Next.apk
(SHA-256 prefix `d67ee7b19cc5`). A is 5019f25. B includes the updated Tiny
ranking and Vietnamese weights, before removing duplicate English counts
and changing settings labels. The following ABBA run pools 16 Vietnamese
and 16 English contexts. It measures the lab build only.

| Round | PSS MiB | Native MiB | Next p50/p95 µs | Completion p50/p95 µs | CPU ms | Wall ms | Charge change µAh (start − end) |
|---|---:|---:|---:|---:|---:|---:|---:|
| A1 | 96.3 | 51.8 | 27.9/52.0 | 25.3/58.5 | 15764.2 | 15893 | 7760 |
| B1 | 74.4 | 31.8 | 4.9/6.8 | 2.9/3.8 | 1976.4 | 1993 | 0 |
| B2 | 75.4 | 32.1 | 5.0/6.9 | 3.0/3.8 | 2021.2 | 2036 | 0 |
| A2 | 96.6 | 51.8 | 25.8/46.7 | 24.6/50.9 | 14194.8 | 14321 | 3880 |

Mean process PSS fell from 96.45 to 74.90 MiB (22.3%) and mean worker
CPU time from 14.98 to 2.00 seconds (86.7%) across two rounds per engine.
All four rounds reported charging and unavailable energy counters. These
readings cannot establish battery savings.

### Editor and standalone checks

After a practice attempt with moving key positions, we restarted KivLab
and used the settled layout. In Search, Search URI and Filter, typing
`tieengs vieetj xiusuu` and deleting twice left `Tiếng việt xíu` in Search
and `tiếng việt xíu` in the other two fields. The cumulative UP → draw
probe captured 53 samples from 69 taps (p50 14 ms, p95 32 ms). Separate
outer-edge taps on Q and P produced `qp`. After deleting both and typing
`tie`, selecting `tiếng` inserted it once.

KivBoard-Tiny-Next-VI-EN.apk (SHA-256 prefix `6731bf1fd1e8`) produced
`Test tiếng việt` in Normal by switching from EN to VI after `Test `.
In VI, typing `test` and choosing `Test` alongside `Tét` also worked in
Normal and Search. The bar showed `việt` for `vieetj`. Filter and Search
URI passed the same Telex and deletion check with the standalone IME.

During the first switch to the standalone IME, four immediate taps for
`test` left Normal empty. In a later KivLab → KivBoard switch, Search
and the bar both showed only `St`. In three repeat switches where the
Telex bar was visible before the first tap, Search showed `Tét` and
offered `Test` every time. RTL cannot establish whether the missing
touches reached the new IME. A bar-only truncation remains unconfirmed.

Shopee VN was absent from Applications. Opening `com.shopee.vn` led to
Google Play sign-in. Neither native nor web Shopee search was tested.
Samsung Keyboard was restored, both test packages were uninstalled and
the device was returned.

## Galaxy S25 Edge, Samsung Remote Test Lab, Hanoi (c08e3ea)

2026-12-17, SM-S937B, Android 16 (API 36), One UI 8.0. Both engines passed
the smoke test before one full ABBA run. A is 5019f25 and B is c08e3ea.
Each round pools 16 Vietnamese and 16 English contexts equally. Latency
percentiles describe individual engine calls across both languages.

| Round | PSS MiB | Native MiB | Next p50/p95 µs | Completion p50/p95 µs | CPU ms | Wall ms | Charge change µAh (start − end) |
|---|---:|---:|---:|---:|---:|---:|---:|
| A1 | 93.5 | 49.9 | 21.6/31.6 | 19.1/40.9 | 10984.0 | 11062 | 3880 |
| B1 | 75.5 | 31.9 | 4.8/6.6 | 2.8/3.6 | 1932.6 | 1946 | 0 |
| B2 | 76.4 | 32.1 | 4.8/6.7 | 2.9/3.6 | 1938.9 | 1952 | 0 |
| A2 | 93.6 | 50.0 | 36.6/57.1 | 32.9/68.7 | 18312.1 | 18453 | 3880 |

Mean process PSS fell from 93.55 to 75.95 MiB (18.8%). Mean worker CPU
time fell from 14.65 to 1.94 seconds (86.8%). A2 used about 67% more CPU
time than A1. With only two rounds per engine, the size of the speedup
is uncertain. All rounds reported charging and unavailable energy counters.
The coarse device charge readings cannot establish battery savings.

### Vietnamese Telex in the KivLab Search field

In landscape, tapping `tieengs vieetj xiusuu` produced `Tiếng việt xíuuu`.
After hiding and reopening the keyboard, two backspaces left `Tiếng việt xíu`.
After a space, taps near the outer edges of Q and P produced `qp`. Two
backspaces cleared that composition. Typing `tie` and tapping the `tiếng`
suggestion produced `Tiếng việt xíu tiếng` with a single insertion.

Shopee VN was absent from the RTL application list. Opening `com.shopee.vn`
led to Google Play sign-in. The native Shopee search field and Shopee web
remain untested. Samsung Keyboard was restored and KivLab was uninstalled.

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
