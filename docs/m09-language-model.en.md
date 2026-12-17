# M09: Dictionary and language model

[Tiếng Việt](m09-language-model.md) · [Roadmap](roadmap.en.md)

KivBoard counts unigrams, bigrams and trigrams offline, separately for English and Vietnamese. Each model uses sentences and phrases written for the project in `core/data/`, versioned with Git. The Vietnamese model counts space-separated syllables. Rust normalizes to lowercase NFC. Punctuation and line breaks separate examples.

After a space, the keyboard considers the last two complete tokens in the sentence. For example, typing `xin ` and choosing `chào` suggests `bạn`. Ranking prefers trigrams, then bigrams and overall frequency. An unknown last token produces no predictions. The bar shows up to three choices. While typing a token, it shows the current text alongside completions or corrections.

Under **Typing**, **Predict next word** works independently of **Learn typed words**. Prediction context is never saved to the dictionary. Predictions skip password and filter fields and editors that disable suggestions or personalized learning. **Vibrate on keypress** uses Android haptics and respects system settings.

This is starter data for checking behavior. The project does not distribute ESDB or Wiktionary data yet and has not measured release coverage. Follow the [M00 license requirements](m00-android-research.en.md) before adding external data.
