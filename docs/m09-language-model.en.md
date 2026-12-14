# M09: Dictionary and language model

[Tiếng Việt](m09-language-model.md) · [Roadmap](roadmap.en.md)

KivBoard counts tokens and token pairs offline, separately for English and Vietnamese. Each model uses sample sentences written for the project in `core/data/`, versioned with Git. The Vietnamese model counts space-separated syllables. Rust normalizes to lowercase NFC and backs off to the token frequency when a pair is unseen.

This is starter data for checking behavior. The project does not distribute ESDB or Wiktionary data yet and has not measured release coverage. Follow the [M00 license requirements](m00-android-research.en.md) before adding external data.
