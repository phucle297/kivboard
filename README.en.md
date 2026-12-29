# KivBoard

[Tiếng Việt](README.md)

**Reduce mistaps with Dynamic Hitbox.** KivBoard adjusts the boundaries between keys as it learns your tapping patterns, and favors letters that commonly come next. Key sizes and positions stay fixed. The [QWERTY simulation](docs/hitbox-benchmark.md) also shows where adaptation can increase errors.

**On-device typing.** KivBoard processes taps and suggestions on your phone. GIFs and Translate need a connection. They are off by default and connect only when you open them. Your text goes to the app you type into. Android and Google Play may go online for optional downloads. [Privacy details](android/app/src/main/assets/privacy.txt).

**54 languages.** New installations start with English only. Open **Languages and layouts → Add language** and search by name or language code. The Play build downloads Vietnamese on request. Other keyboards are available locally. English and Vietnamese include dictionary suggestions and corrections.

**[Download the latest Android APK](https://github.com/phucle297/kivboard/releases/latest/download/KivBoard-release.apk)** · [All releases](https://github.com/phucle297/kivboard/releases)

Open `KivBoard-release.apk` on Android 8.0 or later (arm64-v8a or x86_64) to install the build with Vietnamese data included. If you have a debug build signed with another key, back up any data you want to keep before uninstalling it.

KivBoard is a Vietnamese-first keyboard project, starting with Android. The debug APK registers KivBoard as a system keyboard and includes a settings screen. Run `./gradlew -Pstandalone :android:app:assembleDebug` for a single APK with Vietnamese and English. The default build retains the separate Play language pack.

- [`android/app/`](android/app/) contains the IME and UI; [`android/native/`](android/native/) connects Android to Rust over JNI.
- [`core/`](core/) contains shared input logic and keyboard geometry.
- The [roadmap](docs/roadmap.en.md) tracks milestones and acceptance gates.
- The [M00 experiment](docs/m00-android-ime.en.md) shows how to build a separate debug APK to try Rust and the Android IME.

## Build and check

Install JDK 17, Android SDK Platform 36, Build-Tools 35.0.0, NDK 28.2.13676358, and Rust 1.93 or newer through `rustup`. Point `JAVA_HOME` and `ANDROID_HOME` at the JDK and SDK. Use the Gradle Wrapper at the repo root; no separate Gradle installation is needed.

```sh
rustup target add x86_64-linux-android aarch64-linux-android
./gradlew :android:app:assembleDebug :android:app:lintDebug :android:app:testDebugUnitTest
cargo test --workspace --locked
```

On Windows, use `gradlew.bat` instead of `./gradlew`. The debug APK is at `android/app/build/outputs/apk/debug/app-debug.apk`. GitLab CI runs both command groups; there is no release job yet.

Each push to `main` runs [Android release APK](https://github.com/phucle297/kivboard/actions/workflows/android-release.yml) to build a standalone Vietnamese and English APK. Download `KivBoard-release-<SHA>` under **Artifacts** on a successful run within 30 days. The workflow verifies the APK signature and checks the certificate fingerprint before upload. It requires `ANDROID_KEYSTORE_BASE64` (PKCS12), `ANDROID_KEYSTORE_PASSWORD` (shared by the key and keystore) and `ANDROID_KEY_ALIAS`. The `KLIPY_API_KEY` secret is optional. Without it, users enter their own KLIPY key in settings. Tests and lint must pass before the workflow builds the APK.

To try KivBoard on an emulator, install the debug APK, enable KivBoard in Android's keyboard settings, and choose it in the input method picker. Type in another app to test it; the default APK excludes the M00 probe.

## Trying M16–M20

Turn on **Keyboard → Show number row** to add `1–0` above the letters. This setting is off by default.

Under **Languages and layouts**, tap **Tiếng Việt** and choose **VNI** to use numeric modifiers. The number row appears with VNI unless you turn off **Show number row**. For example, `tie61ng` → `tiếng`. Repeat a digit to remove the mark and type the number, as in `a11` → `a1`. Digits stay literal in words that are not Vietnamese syllables, such as `covid19`. Telex remains the default. Type `w` for `ư`, `W` for `Ư`, `ww` for a literal `w`, and `duawf` for `dừa`.

In VI mode, a Telex modifier immediately after a vowel takes priority even when the keys spell an English word. For example, `his` → `hí`, `His` → `Hí`, `thee` → `thê`, `how` → `hơ` and `howr` → `hở`. Repeat the modifier to type the original letters, as in `hiss` → `his`, `theee` → `thee` or `howw` → `how`.

KivBoard applies Telex rules to the current syllable. We check the results against [x-UniKey 1.0.4](https://www.unikey.org/linux.html) with its default settings. VI does not switch to English automatically. Typing `wuwa` shows `ư` → `ưu` → `uuw` → `uuwa`. Type `hisstory` for `history`. To type in English, enable EN in Languages and switch to it with the globe key.

In **Text shortcuts**, enter one mapping per line such as `brb=Be right back`. Type the shortcut followed by Space or punctuation in a normal text field. Press Backspace right after that to undo a replacement or autocorrection. KivBoard corrects words and suggests corrections only when **Autocorrect** is on. Enable **Swipe left on Delete** to delete one word. Under **Keyboard**, choose one-handed mode for portrait typing or reorder toolbar shortcuts.

### Paste, autofill and online features

After you copy text, the suggestion bar shows a **Paste** button for 3 minutes. On Android 11 and later it also shows suggestions from your phone's autofill service, such as 1Password. If the service offers nothing in a sign-in or card field, tap its name to ask again. If it still offers nothing, the button opens its app.

**Suggest codes from notifications** under **Keyboard** shows a code from email and other app notifications for 5 minutes. It needs notification access, and codes stay in memory only. Android 15 and later may hide codes from KivBoard.

**Suggest codes from SMS** is on by default and needs Google Play services. When a message with a code arrives while you sign in, the system asks whether to share that one message. Tap **Allow**, then tap the code on the bar. The GitHub and Google Play builds behave the same.

Under **Online features**, turn on the tools you want:

- **GIFs and stickers** searches KLIPY. The receiving app must accept images from the keyboard.
- **Translate** downloads language packs from Google, then translates on your phone.

Translate works on your selection, or on the whole field if nothing is selected. You see the result before you tap **Replace**.

Double-tap **Shift** to turn on Caps Lock. A line appears under the arrow. Tap Shift once to unlock. Hold **Space** until the key labels disappear, then drag to move the cursor. Lift your finger to resume typing. A quick tap still inserts a space.

Under **Languages and layouts**, tap a language to preview its keyboard. For Latin alphabets choose QWERTY, Dvorak, Colemak, Colemak-DH, Canary, Workman, AZERTY, QWERTZ or **Custom layout**, then press **Apply**. For example, keep English on QWERTY and use Canary for Vietnamese. For Latin languages with additional characters, hold a letter to type a variant such as `ñ` or choose between `é`, `è`, `ê` and `ë`. Other scripts have dedicated layouts. Tap **123** and use the page key for additional characters.

On Dvorak the top row starts with `'`, `,`, `.` and Q and Z sit on either side of Space. Colemak, Colemak-DH, Canary and Workman add `;` at the end of the top row. Tap **Shift** to type `"`, `<`, `>` or `:` on these keys. The **123** and **#+=** symbol pages stay the same.

On the full-width portrait phone layout, hold the period key to type a comma or tap **123** and select the comma. The equals sign is on the **#+=** page.

Tap the globe to switch between enabled languages or hold it to open settings. Tap **123** for numbers and symbols or **Shift** to capitalize the next letter. In ordinary text fields, tap the mic after granting permission and installing an on-device speech pack (Android 12+). Tap × to cancel. Tap the smiley to open the emoji picker. Tap **ABC** at bottom left to return to letters or the mic at bottom right to dictate. Swipe sideways through every category, choose one along the bottom or tap the magnifier beside the mic and type `developer`. Hold a supported emoji to choose a skin tone. The clock icon opens your last 20 emoji. Turn off **Remember recent emoji** in settings to clear them and stop saving. The mic and emoji keys are disabled in private fields.

Dark, Light and System apply to both the keyboard and settings. Under **Highlight color**, choose blue (default), purple, pink, orange, yellow, green or gray. Tap **Add color** to enter a hex code or use the RGB sliders. Hold a custom color to edit or delete it. The palette keeps the five most recently saved colors. The new 100% default uses 90% of the previous row height. Key size defaults to 4/5. Choose 5/5 for narrower gaps. Email address fields stay lowercase after a period. Tap Shift to capitalize manually.

The top bar shows only word suggestions. Tap the arrow on the left to show the tools, then tap **Clipboard** and turn on history to reuse copied text. Tap a clip to paste it, tap its trash icon to delete it or choose **Clear all**. Turning off history also clears the clips saved by KivBoard.

History is off by default. When enabled, KivBoard stores up to 20 text clips of up to 4,096 characters each on this device, including while the keyboard is hidden and the service is running. Tap the pin to keep a clip at the top. The service removes unpinned clips older than one hour when running. Clearing all clips or disabling history also removes pins. KivBoard skips clips marked sensitive by the source app when recording history. In password fields you can still select a saved clip or tap **Paste current clipboard** even with history off. Some apps may leave sensitive text unmarked.

Letter keys adapt near shared edges by up to 12% in each direction. Key centers stay fixed. Immediate backspace discards the latest tap sample. Each layout and posture has a separate profile. Consistent rightward drift on the right side can extend Space into the adjacent period key by up to 12% of its width. Choose **Reset touch adjustments** to clear only these profiles. Only sample weights and rounded average offsets per region are saved locally for this feature. Individual touch coordinates and key sequences are never saved in these profiles. Password fields and editors that disable personalized learning use the original targets.

Confirming a reset removes custom layout, touch profiles, learned words, clipboard history and recent emoji. Android manages microphone permission separately.
