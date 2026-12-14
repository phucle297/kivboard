# M00: Android input foundation

[Tiếng Việt](m00-android-research.md) · [Roadmap](roadmap.en.md)

M02 can start with synthetic fixtures and no dictionary. M07 will start with **Telex**. M09 will clean and package data after the distribution conditions below are met.

## Dictionary sources for M09

| Language | Source checked | Conditions before distribution |
| --- | --- | --- |
| US English | [ESDB/SCOWL `en_US.txt`, release 2026.02.25](https://github.com/en-wl/wordlist-diff/blob/rel-2026.02.25/en_US.txt). Read 109,902 unique UTF-8 entries; `color` is present and `colour` is absent. | The [Copyright file](https://raw.githubusercontent.com/en-wl/wordlist-diff/rel-2026.02.25/Copyright) permits use, modification, and distribution. Keep the copyright notice in every copy and include the permission notice in distribution documentation. This decision covers only this US wordlist and does not extend to the COCA corpus, affix files, or the ESDB database. |
| Vietnamese | [Raw Wiktextract data from Vietnamese Wiktionary](https://kaikki.org/viwiktionary/rawdata.html), extracted on 2026-11-03 from the 2026-10-02 dump. Filtering for `lang_code=vi`, taking `word`, normalizing to NFC, and deduplicating gave 41,797 entries, including 35,494 with spaces. `bàn phím`, `hòa`, and `hoà` are present. | [Kaikki](https://kaikki.org/viwiktionary/) follows Wiktionary's licenses. For eligible text, use [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/): keep the source of each entry for attribution, mark changes, release adapted data under the same license, and impose no extra restrictions. Check exceptions and any extra attribution required for imported content under [section 7 of Wikimedia's terms](https://foundation.wikimedia.org/wiki/Policy:Terms_of_Use#7._Licensing_of_Content). |

M09 must record the source, version, SHA-256, and filter rules; keep adapted data separate from code and review the distribution channel's terms before packaging. Kaikki's download URL is rolling; the checked snapshot's SHA-256 is `1f0abd21982660b5fc2eff5eb3fbacbed2d9fe8f476af794dbed0d927ffb8187`. Entry counts describe the input data, not suggestion quality or word frequencies. No third-party dataset has been added to the repo or APK; training corpora and model weights need their own review.

Viet74K and LibreOffice's Vietnamese dictionary are not the defaults: both list GPLv2 and need a separate review of their distribution obligations. The `vntk/dictionary` repo's MIT label is insufficient to clear dictionary data whose provenance the project does not explain.

## Input scope and verification

- M02: Kotlin owns the input session, `InputConnection`, and field classification. Rust gets key events and keyboard-owned composing text and returns edit actions. The first version does not read surrounding editor text. If offsets are needed, state their units; Kotlin converts to UTF-16 before calling Android.
- M04: Reset composing state when the field changes or the connection closes. In password fields or fields that cannot be classified as safe, allow direct input only, without composition, suggestions, or learning from text. Respect the app's no-suggestions and no-learning flags. Basic typing works offline without network, microphone, or extra permissions and does not log typed content.
- M07: Start with Telex, for example `Tieengs Vieetj` → `Tiếng Việt`; VNI is out of initial scope. Use synthetic passages covering combining marks, emoji, deletion, field changes, and accent placement. On an emulator, verify the resulting text and composing ranges before measuring p50/p95 latency from a key event to the editor update call, for cold and warm runs. Record Android version, ABI, revision, and sample count; use the baseline to set budgets in M25.

The [JNI and Android IME experiment](m00-android-ime.en.md) verified Unicode and switching to a password field on Android 15. The rules above are acceptance criteria for future implementation, not test results for a finished keyboard.
