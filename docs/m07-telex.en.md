# M07: Vietnamese Telex input

[Tiếng Việt](m07-telex.md) · [Roadmap](roadmap.en.md)

KivBoard uses Telex by default in ordinary text fields. Try `tieengs`, Space, then `vieetj` to type `tiếng việt`. Press **Backspace** to delete the last composing character, or **Space** or **Enter** to commit the word. Password fields and other fields that disallow composition receive literal keys.

| Keys | Result |
| --- | --- |
| `s`, `f`, `r`, `x`, `j` | The sắc, huyền, hỏi, ngã, and nặng tones. |
| `aa`, `aw`, `ee`, `oo`, `ow`, `uw`, `uow`, `dd` | `â`, `ă`, `ê`, `ô`, `ơ`, `ư`, `ươ`, `đ`. |
| `z` when a word has marks | Remove the marks, for example `ddaaufz` → `dau`. |
| Repeat a modifier | Remove that mark and insert the literal key, for example `mass` → `mas`. |

Rust handles the composition in Unicode NFC. Run `cargo test --workspace --locked` to verify tones, letter shapes, early and late tone placement, and decomposed Unicode text. On the Android 15 emulator, the keyboard typed `tiếng việt`, deleted and reinserted `t`, committed with Space, and entered literal `as` in a dummy password field.

M07 supports lowercase on the current layout. Starting with M08, **VI/EN** switches between Telex and literal English input. The keyboard commits the current word before switching and remembers the choice on the device.
