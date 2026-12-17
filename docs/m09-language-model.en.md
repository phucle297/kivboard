# M09: Dictionary and language model

[Tiếng Việt](m09-language-model.md) · [Roadmap](roadmap.en.md)

KivBoard counts unigrams, bigrams and trigrams offline, separately for English and Vietnamese. Each model uses sentences and phrases written for the project in `core/data/`, versioned with Git. The Vietnamese model counts space-separated syllables. Rust normalizes to lowercase NFC. Punctuation and line breaks separate examples.

After a space, the offline [Tiny Transformer](tiny.md) considers up to six tokens from the same sentence. It ranks candidates from the dictionary and fills empty slots. Completions reuse the resulting shortlist. The bar shows at most three choices.

Under **Typing**, **Predict next word** works independently of **Learn typed words**. Opting in promotes pairs and triples after two confirmations. Each language stores at most 256 entries as a digest of one or two previous words, a dictionary word and its count. Disabling learning or selecting **Clear learned words** clears both profiles. Predictions skip password and filter fields and editors that disable suggestions or personalized learning. Learning also skips search fields. **Vibrate on keypress** respects Android haptic settings.

## Reproducing the n-gram baseline

The bundled counts use [Tatoeba detailed text exports](https://tatoeba.org/en/downloads) dated 2026-12-12. The [credits shipped with the app](../android/app/src/main/assets/tatoeba.txt) list contributors, URLs, SHA-256 hashes and [CC BY 2.0 FR](https://creativecommons.org/licenses/by/2.0/fr/). Credits are available under Manage KivBoard. No ESDB or Wiktionary data is bundled.

Download each detailed export in the credits to a directory outside the repository as `vie.tsv.bz2` and `eng.tsv.bz2`. Weekly URLs change. The script verifies the snapshot before processing. Review provenance, licensing, filters and test results before changing a hash.

```sh
python3 core/data/import_tatoeba.py /path/to/exports --eval
cargo run --release --locked -p kivboard-core --example evaluate -- /path/to/exports
```

The importer skips uncredited and long sentences, filters stock names, fragments and selected sensitive terms, then counts NFC lowercase tokens and transitions within punctuation boundaries. Vocabulary and per-context limits keep the output small. No raw sentences ship. The native loader blends counts with weighted local samples and builds short-prefix indexes off the UI thread. English ships in the base app and Vietnamese in its language pack.

Sentence IDs divisible by 20 are excluded from external training. Evaluation uses these Vietnamese IDs and English IDs divisible by 600. Each eligible token after the first in a run is a prediction target. Prefix tests give the first character for targets of at least three characters. The baseline uses only the original KivBoard samples. The expanded model also ranks completions by prior context.

| Language | Targets | Top 1 before → after | Top 3 before → after | Top 2 completion hits before → after |
| --- | ---: | ---: | ---: | ---: |
| Vietnamese | 12,128 | 1,093 → 2,989 | 1,836 → 4,653 | 1,792 → 4,208 of 9,276 |
| English | 18,033 | 562 → 4,048 | 611 → 6,548 | 2,098 → 4,961 of 13,968 |

Similar sentences may occur across partitions. These figures describe this filtered snapshot only. They do not measure real messaging accuracy, user preferences or competing keyboards.
