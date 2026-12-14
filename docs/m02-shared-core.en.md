# M02: Input contract

[Tiếng Việt](m02-shared-core.md) · [Roadmap](roadmap.en.md)

Kotlin owns the input session, classifies the field, and calls `InputConnection`. Rust keeps no state. Each call receives only a key event and the keyboard-owned composition. Rust neither reads surrounding editor text nor normalizes Unicode, and it returns no offsets.

| Event | Rust edit action |
| --- | --- |
| `InsertText(text)` with nonempty text | `SetComposition` with the entire composition after appending `text`. |
| `Commit` with an active composition | `CommitComposition` with that composition verbatim. |
| Empty insert or commit without a composition | No action. |

Kotlin updates its copy of the composition only when the editor accepts the action and clears the copy when the input session changes. This JNI bridge is for the probe only. Backspace, system keys, and the production keyboard's session handling belong to later milestones.

## Check on Android 15

Run `cargo test --workspace --locked`, then [build and install the probe](m00-android-ime.en.md#build-and-install) on an x86_64 emulator. Start with an empty **Ordinary text** field and tap **Inspect ordinary text** after each step:

| Step | Expected result |
| --- | --- |
| **Compose** | `Tiếng`, UTF-16 range `0..7`. |
| **Replace** | `Tiếng Việt 🚀`, range `0..15`. Rust appends the new text to the composition received from Kotlin; Android replaces the entire composing span. |
| **Commit** | Text stays unchanged without duplication and the range becomes `-1..-1`. |
| **Compose**, then switch to **Password (dummy only)** | The password field stays empty and all three buttons are disabled. Back in the ordinary field, **Commit** stays disabled until the next **Compose**. |

All four steps passed on the API 35 x86_64 emulator. The check matched the exact Unicode text and UTF-16 ranges and confirmed that **Commit** could not reinsert the composition after a field switch. This milestone did not require a physical phone.
