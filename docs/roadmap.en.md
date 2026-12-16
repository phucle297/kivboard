# KivBoard roadmap

[Tiếng Việt](roadmap.md)

KivBoard prioritizes Vietnamese input and focuses on shipping Android first. The Rust core owns input logic; Android manages OS integration, keyboard lifecycle, and rendering. M00 validates choices that would be costly to change later.

**M15–M20 checks at `541877a` (15 Dec 2026).** The debug APK build, Android Lint, all five Android unit tests, and the Rust suite passed. A separate editor app on the Android 15 x86_64 emulator (440 × 900, KVM and SwiftShader) did not reproduce the SurfaceControl timeout seen when opening the emoji panel on Android 9 at `ae8051e2`. On-device speech recognition was unavailable on Android 9.

**Next: test M27 and M28 together on PKU110.** Use the Beta APK to type and edit Vietnamese and English in two apps, switch languages with 🌐, insert several emoji, adjust keyboard size and key spacing, and rotate to check the split layout. The test APK includes Telex; the M29 release bundle still delivers it through Google Play.

Milestone IDs stay stable for reference. M01 can run alongside M00 because it only sets up build entry points. Milestones within a phase do not have to run in numerical order. Mark a milestone complete only when its checks have run.

## Foundation and Vietnamese input

This phase ends when users can enable the Android keyboard and enter, edit, delete, and commit Vietnamese text in another app, with layout and composing-text cases verified.

- [x] M00 — Research: the [Rust bridge and IME](m00-android-ime.en.md) passed the Unicode and password-field probe on an Android 15 emulator. The [research findings](m00-android-research.en.md) record candidate data sources, distribution conditions, Telex, sensitive-input boundaries, and what to measure. This milestone did not require a physical device.
- [x] M01 — Repository Foundation: built and verified the debug APK signature, ran Android Lint via the Gradle Wrapper, and ran `cargo test --workspace --locked` on a dev machine. GitLab CI has both jobs. There were no behavior tests or keyboard to enable at this stage.
- [x] M02 — Shared Core: the [input contract](m02-shared-core.en.md) passed Rust tests and a Kotlin → Rust → editor round trip on the Android 15 emulator. The default APK excludes the probe.
- [x] M03 — Layout Engine: Rust divides the keyboard area into rows with weighted key widths. Tests check two viewport sizes, shared edges owned by the right or lower key, and misses at the outer edge.
- [x] M04 — Android IME: enabled and selected KivBoard on the Android 15 emulator, typed and deleted in a separate editor, committed with Space, and ended composition on field change or keyboard dismissal.
- [x] M05 — Renderer: native buttons use the same Rust-computed bounds for rendering and touch, with pressed feedback. Checked on the Android 15 emulator.
- [x] M06 — Responsive Modes: the editor stays visible in landscape without fullscreen extraction. Checked rendering and taps at key boundaries at 320×640, 640×320, and 420×520 on the emulator.
- [x] M07 — Vietnamese: [Telex](m07-telex.en.md) passed tone, letter-shape, and decomposed Unicode tests. The Android 15 emulator typed, deleted, and committed `tiếng việt`; the password field received literal keys.

## Typing quality

This phase ends when a fixed evaluation set shows improvement over the baseline and users can turn off correction or learning from typed text.

- [x] M08 — English & Multilingual: VI/EN commits the current word before switching between Telex and literal input. Both modes verified on the Android 15 emulator.
- [x] M09 — Dictionary & LM: the [starter corpus](m09-language-model.en.md) builds separate offline dictionaries and unigram/bigram models for Vietnamese and English.
- [x] M10 — Spatial Touch: Rust ranks nearby keys by normalized distance and preserves rankings when the layout scales.
- [x] M11 — Adaptive Hitbox: learns a horizontal offset during the session and shifts only letter boundaries, by up to 12%. Emulator checks confirmed an edge changed after calibration while password fields kept the original bounds.
- [x] M12 — Autocorrection: off by default. Compared `hlelo` with the switch on and off on the emulator. Since M26, Space or Enter corrects only swapped neighbors or one extra/missing repeated letter when the active dictionary has a unique top candidate.
- [x] M13 — Personalization: opt-in, with at most 128 existing dictionary words per language. Data stays on device, skips sensitive fields, and clears on request or when turned off. The emulator checked learned-word ranking and the result after clearing.
- [x] M14 — Glide Typing: offline English-only prototype, off by default. Turn on **English glide typing** in keyboard settings, then slide across letter centers. Rust matches the path against the starter dictionary, skips unknown paths and ties, and adds a space after a match. The emulator checked `hello`, taps, an unmatched path, and VI mode. Accuracy on a real typing dataset has not been measured.

Start measuring at M07. M09 uses data with reviewed licenses; M11 uses signals from M10; M12 uses the dictionary and evaluation set. M13 needs privacy-preserving defaults and must not learn from sensitive fields. M14 depends on the layout engine and language model.

## Android features and release gates

Experiments outside the agreed scope do not block release. M23–M26 collect release evidence, but work on these areas begins alongside feature milestones.

- [x] M15 — Layout Editor: **Letter layout** in settings lets users reorder the 26 letters across three rows, save on device, and restore QWERTY. Control keys stay fixed. The emulator verified duplicate rejection, typing on a moved key, persistence after reopening, and restoring defaults.
- [x] M16 — Voice: Mic uses Android 12+ on-device speech for `vi-VN`/`en-US`. On Android 13+, request the pack in KivBoard settings and confirm **Download** if Android prompts. The Android 15 emulator verified mic permission denial and grant, no late insertion on cancel or switching to a password field, and typing with a missing pack. With networking disabled, build `bb6623b` inserted each virtual-mic sample once: EN `The weather is nice today` and two human recordings from Lingua Libre, [anh hùng ca](https://commons.wikimedia.org/wiki/File:LL-Q9199_(vie)-Jessica_Nguyen_(Pamputt)-anh_h%C3%B9ng_ca.wav) and [anh em](https://commons.wikimedia.org/wiki/File:LL-Q9199_(vie)-Jessica_Nguyen_(Pamputt)-anh_em.wav). Earlier synthetic Vietnamese samples returned empty results; these checks did not measure accuracy across speakers or on physical devices.
- [x] M17 — Clipboard: Paste reads up to 32,768 UTF-16 units on tap without history. On Android 9, typing `vow` then pasting `Việt 🐱` produced `vơViệt 🐱`; clips marked sensitive and URI-only clips changed nothing. Android 15 pasted Vietnamese text and joined emoji unchanged and disabled Paste in the password field.
- [x] M18 — Emoji & Media: the offline picker has 24 emoji, categories, Vietnamese/English keyword search, and clearable on-device recents. Tap ☺ and type a keyword without accents or tap the group name to cycle categories. Unit tests cover search in both languages. Android 15 inserted `😀` and `👩🏽‍💻` without losing the composing `vơ`, found `🐱` for `cat`, saved an emoji to Recent after opt-in, and disabled the picker in the password field. GIFs and stickers are out of scope.
- [x] M19 — Themes: Dark (default) and Light rendered correctly on Android 15. System followed Android's light/dark mode on reopening the keyboard. The `q` key brightened in Dark and darkened in Light while held, then returned to its original color on release. The adjacent key did not change color.
- [x] M20 — Settings: Holding VI or EN opened settings. Android 15 retained language, theme, and layout across an app restart. Canceling reset kept the data; confirming restored VI, QWERTY, and Dark, erased emoji history, and kept the mic permission. History defaults off. Turning it off erased saved recents, and turning it back on did not restore them.
- [x] M21 — Neural LM: compared next-word prediction using an 8-dimensional embedding, 30 training epochs, three initializations, and the same project-authored starter data as the unigram/bigram baseline. On the 32 held-out M26 phrases, English top-1/top-3 hits were 17/20 out of 96 for the count model and 13–14/13–16 for the neural model. Vietnamese was 0/0 out of 95 for the count model and 0–1/0–1 for the neural model. The shared vocabulary covered only 28/96 English targets and 22/95 Vietnamese targets. Kept the count model because the candidate did not reliably improve quality. No integration or private-field behavior changed, and the rejected candidate did not proceed to Android performance testing.
- [x] M22 — Additional Features: drag Space horizontally to move the cursor; tapping still inserts one space. The Android 15 editor navigated across `ắ` and `👩‍💻` as units. Releasing after a drag added nothing, even at the end of the text. Cursor drag is disabled in private fields and during emoji search; the keyboard does not read editor text to move. Other features need separate scope.
- [x] M23 — Accessibility: on the Android 15 emulator at 320 dp, choosing Move cursor left from the TalkBack 15 Actions menu left the caret at offset 2 because the editor received only the key-up event. After deferring the keystroke to let the menu close, TalkBack gestures moved the caret in `XY` from 2 → 1 → 2. Swipe navigation reached `q` through `p` in order and went both ways across comma, Space, and period; activating Space inserted one space. The accessibility API opened settings via a long click on the language key, and password fields exposed neither cursor action. The ten-letter row still has touch targets about 31–32 dp wide.
- [x] M24 — Security: the APK requests only microphone permission and has no Internet permission; the IME service requires `BIND_INPUT_METHOD`. The packaged rules exclude SharedPreferences from backup and device transfer. Build `acdb7be` pasted `Việt 👩‍💻` unchanged, ignored sensitive and URI clips, and disabled Paste and Mic in password fields. The candidate passed the emulator microphone permission checks. Transfer between two physical devices is no longer an acceptance criterion and remains unverified.
- [x] M25 — Performance: Android 15/API 35 x86_64, temporarily instrumented `5793109` debug build, from `q` release in Telex to just before `setComposingText`: p50/p95 25/43 ms over 60 paced taps after the first, about 49 MiB PSS; 31/66 ms across six first taps in six new processes, out of ten attempts. Excluded a rapid injection run that registered only 84/101 taps. The earlier measurement through the editor receiving the change was 29/45 ms (100 samples, based on `2738eed`). Closed on emulator evidence, including the candidate rapid-typing check below. The Samsung RTL trial stopped before KivBoard could be enabled; there are no ARM64 measurements or performance budgets.
- [x] M26 — Typing Quality: Android 15 produced `tiếng việt` from `tieengs vieetj`; Rust Telex matched 8/8 Vietnamese phrases. Narrower autocorrect preserves the 13 earlier false-correction examples and still corrects `hlelo`, `helo` and `helllo`. A follow-up set of 32 phrases exposed `gói` → `gió`; after blocking marked vowel swaps, none of the 111 Vietnamese syllables or 112 English words in that set changed. Synthetic transpositions recovered 134/160 Vietnamese and 334/334 English cases; arbitrary deletions recovered 0/134 and 19/326, with one wrong English correction. The user confirmed that Telex and autocorrect both worked on PKU110 with test APK `afb6de8`. Autocorrect still defaults off; M28 continues validation across more devices and real typing samples.
- [ ] M27 — Android Alpha: on at least one physical ARM64 device, install and enable the IME, type and edit Vietnamese and English in two apps, then switch to a password field and check for crashes or dropped text. Installation and enablement passed on a physical device via Samsung Remote Test Lab.
  - [x] Hold Space to move the cursor: trackpad mode hides key labels and supports horizontal and vertical dragging and continued movement at the edge. Android 15 emulator checks covered all four directions, reaching the start of the line, and tapping Space to insert one space. The user confirmed that cursor dragging felt right on PKU110 with test APK `e79aa47`.
  - [x] Hold Backspace ⌫: the Android 15 emulator verified repeat deletion and the switch to word deletion in ordinary fields. On PKU110, the user tried holding ⌫ in an ordinary field and confirmed character-only deletion in a password field and normal Telex typing after returning to an ordinary field.
- [ ] M28 — Android Beta: after Alpha, repeat the main input flow on physical devices across Android versions, review dictionary quality and user feedback, and fix release blockers. No users have been invited.
  - [ ] Languages: Settings adds or removes keyboards from the globe key's rotation and keeps at least one enabled. Alongside English and Telex, Spanish (QWERTY), French (AZERTY), and German (QWERTZ) have accent pages. Autocorrect still supports English and Vietnamese only. Physical-device confirmation remains open.
  - [ ] Emoji: the Beta APK bundles offline Emojibase/Unicode CLDR data with 3,963 entries, including 1,923 base emoji and 2,040 variants. The picker has nine categories, Vietnamese and English search, and skin tones on long press. It uses Android artwork because iPhone redistribution rights have not been verified, displays glyphs supported by the device, and inserts Unicode text. Android 15 emulator checks covered browsing, searching, and inserting `👍🏽`; physical-device confirmation remains open.
- [ ] M29 — Google Play: sign the AAB with the upload key and use [Play App Signing](https://support.google.com/googleplay/android-developer/answer/7384423) to sign the APKs Play distributes. Verify a clean install from Internal testing and an upgrade from a Play build with a lower `versionCode`. Complete M24–M28, the store listing, privacy policy, and Data safety form before Production. For personal accounts created after 13 November 2023, [Closed testing](https://support.google.com/googleplay/android-developer/answer/14151465) requires at least 12 testers opted in continuously for 14 days before applying for Production access.

For physical-device checks, record the build, device model, Android version, editor app, results and open issues. Emulator results do not clear the Alpha or Beta gates.

**Candidate checks at `dcc644f` (16 Dec 2026).** M24: Local Transport on Android 15 rejected the backup. Typing still worked after denying microphone access in the Android dialog. After granting access, the offline `en-US` recognizer opened the mic in an ordinary field and closed it on switching to a password field. Tapping Mic in the password field did not start a new session. The emulator lacked the `vi-VN` pack, so this run did not verify Vietnamese transcription.

**Smart Switch trial (outside M24 scope).** On Samsung Remote Test Lab, the Galaxy S26 FE reached Wi-Fi Direct pairing, while the Galaxy Tab S12 Ultra did not launch Smart Switch after accepting the download. The devices did not pair or transfer data.

M25–M26: on the Android 15 x86_64 emulator, 50 repetitions of `qp` arrived in order (100/100 characters) over a 4.464-second injection run. This does not measure per-key latency. The editor received `việt wash hello ` using Telex, the language key, and autocorrect. Physical ARM64 measurements, real typing data, and Beta feedback are still open.

M27–M29: the test-key-signed release APK installed on a Galaxy Tab S12 Ultra (`SM-X940_KR4`, Android 17) via Samsung Remote Test Lab. KivBoard became the default keyboard and appeared in Chrome; physical-device typing and editing were not confirmed. The unsigned `0.1.0` APK and AAB contain `arm64-v8a` and `x86_64`; the APK and ELF segments passed 16 KiB alignment checks. A clean test-key install passed on the Android 15 emulator. Play App Signing has not been configured and no AAB has been uploaded to Play Console.

## iOS and maintenance

Defer all iOS experiments and development until after M29 (Android Release). When M30 begins, verify Rust core reuse and keyboard extension limits. iOS has its own release quality and privacy gates.

- [ ] M30 — iOS Foundation
- [ ] M31 — iOS Renderer
- [ ] M32 — iOS Intelligence
- [ ] M33 — iOS Features
- [ ] M34 — iOS Release
- [ ] M35 — Maintenance
