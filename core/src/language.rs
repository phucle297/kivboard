//! Offline unigram, bigram and trigram counts.

use std::collections::BTreeMap;
use std::sync::LazyLock;
use unicode_normalization::UnicodeNormalization;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Language {
    Vietnamese,
    English,
}

#[derive(Default)]
pub struct LanguageModel {
    words: BTreeMap<String, u32>,
    prefixes: BTreeMap<String, Vec<String>>,
    short: BTreeMap<String, Vec<String>>,
    followers: BTreeMap<String, BTreeMap<String, u32>>,
}

impl LanguageModel {
    /// Builds counts from NFC lowercase alphabetic tokens, with no context
    /// across punctuation or lines. Vietnamese counts space-delimited syllables.
    pub fn from_corpus(corpus: &str) -> Self {
        Self::with_counts(corpus, "")
    }

    /// Seed the model with local typing examples and blend in filtered counts.
    pub fn with_counts(corpus: &str, counts: &str) -> Self {
        let mut model = Self::default();
        for sentence in corpus.split(['\n', '.', '!', '?', ',', ';', ':']) {
            let mut previous: Option<String> = None;
            let mut older: Option<String> = None;
            for token in sentence.split_whitespace() {
                let normalized: String = token.to_lowercase().nfc().collect();
                if !normalized.chars().all(char::is_alphabetic) {
                    previous = None;
                    older = None;
                    continue;
                }
                *model.words.entry(normalized.clone()).or_default() += 1;
                if let Some(prev) = &previous {
                    if let Some(first) = &older {
                        *model
                            .followers
                            .entry(format!("{first} {prev}"))
                            .or_default()
                            .entry(normalized.clone())
                            .or_default() += 1;
                    }
                    *model
                        .followers
                        .entry(prev.clone())
                        .or_default()
                        .entry(normalized.clone())
                        .or_default() += 1;
                }
                older = previous.replace(normalized);
            }
        }
        if !counts.is_empty() {
            for count in model.words.values_mut() {
                *count *= 20;
            }
            for options in model.followers.values_mut() {
                for count in options.values_mut() {
                    *count *= 25;
                }
            }
        }
        for line in counts.lines() {
            let Some((phrase, raw)) = line.split_once('\t') else {
                continue;
            };
            let Ok(n) = raw.parse::<u32>() else { continue };
            if n == 0 || phrase.is_empty() || phrase.len() > 96 {
                continue;
            }
            let target = match phrase.rsplit_once(' ') {
                Some((key, word)) if !word.is_empty() => model
                    .followers
                    .entry(key.to_owned())
                    .or_default()
                    .entry(word.to_owned())
                    .or_default(),
                None => model.words.entry(phrase.to_owned()).or_default(),
                _ => continue,
            };
            *target = target.saturating_add(n);
        }
        for word in model.words.keys() {
            let plain: String = word
                .nfd()
                .filter(|&c| !unicode_normalization::char::is_combining_mark(c))
                .map(|c| if c == 'đ' { 'd' } else { c })
                .collect();
            if plain != *word {
                model.prefixes.entry(plain).or_default().push(word.clone());
            }
            model
                .prefixes
                .entry(word.clone())
                .or_default()
                .push(word.clone());
        }
        // Bound first-keystroke work even for very common prefixes.
        for (key, words) in &model.prefixes {
            let mut prefix = String::new();
            for c in key.chars().take(2) {
                prefix.push(c);
                let best = model.short.entry(prefix.clone()).or_default();
                for word in words {
                    if word == &prefix || best.contains(word) {
                        continue;
                    }
                    let score = model.words[word];
                    let pos = best
                        .iter()
                        .position(|w| {
                            model.words[w] < score || (model.words[w] == score && w > word)
                        })
                        .unwrap_or(best.len());
                    if pos < 3 {
                        best.insert(pos, word.clone());
                        best.truncate(3);
                    }
                }
            }
        }
        model
    }

    /// Return up to two completions, also matching unaccented Vietnamese input.
    pub fn completions(&self, typed: &str) -> Vec<String> {
        self.complete_after(typed, "")
    }

    pub fn complete_after(&self, typed: &str, context: &str) -> Vec<String> {
        if typed.is_empty() || typed.len() > 96 {
            return Vec::new();
        }
        let prefix: String = typed.to_lowercase().nfc().collect();
        let mut matches = Vec::new();
        if let Some(best) = self.short.get(&prefix) {
            matches.extend(best.iter().map(String::as_str));
        } else {
            for (word, entries) in self.prefixes.range(prefix.clone()..) {
                if !word.starts_with(&prefix) {
                    break;
                }
                for candidate in entries {
                    if *candidate != prefix {
                        matches.push(candidate.as_str());
                    }
                }
            }
        }
        let likely = self.predict(context);
        for &word in &likely {
            if word != prefix
                && (word.starts_with(&prefix)
                    || word
                        .nfd()
                        .filter(|&c| !unicode_normalization::char::is_combining_mark(c))
                        .map(|c| if c == 'đ' { 'd' } else { c })
                        .collect::<String>()
                        .starts_with(&prefix))
            {
                matches.push(word);
            }
        }
        matches.sort_unstable_by_key(|word| {
            (
                likely.iter().position(|w| w == word).unwrap_or(3),
                std::cmp::Reverse(self.frequency(word)),
                *word,
            )
        });
        matches.dedup();
        matches
            .into_iter()
            .take(2)
            .map(|word| {
                if typed.chars().all(char::is_uppercase) && typed.chars().count() > 1 {
                    word.to_uppercase()
                } else if typed.starts_with(char::is_uppercase) {
                    let mut chars = word.chars();
                    chars.next().unwrap().to_uppercase().chain(chars).collect()
                } else {
                    word.to_owned()
                }
            })
            .collect()
    }

    /// Prefer the last two tokens, then back off to the last token. Never
    /// surface an unrelated global suggestion for an unknown context.
    pub fn predict(&self, context: &str) -> Vec<&str> {
        let normalized: String = context.to_lowercase().nfc().collect();
        let Some(last) = normalized.split_whitespace().next_back() else {
            return Vec::new();
        };
        let options = self.followers.get(last);
        let specific = self.followers.get(&normalized);
        let mut ranked: Vec<_> = options
            .into_iter()
            .chain(specific)
            .flat_map(|map| map.keys())
            .collect();
        ranked.sort_unstable_by_key(|word| {
            let exact = specific
                .and_then(|map| map.get(*word))
                .copied()
                .unwrap_or(0);
            let pair = options.and_then(|map| map.get(*word)).copied().unwrap_or(0);
            (
                std::cmp::Reverse((exact, pair, self.frequency(word))),
                *word,
            )
        });
        ranked.dedup();
        ranked.into_iter().take(3).map(String::as_str).collect()
    }

    pub(crate) fn lookup(&self, word: &str) -> Option<&str> {
        self.words.get_key_value(word).map(|(key, _)| key.as_str())
    }

    /// Iterates over normalized dictionary entries in stable order.
    pub fn words(&self) -> impl Iterator<Item = &str> {
        self.words.keys().map(String::as_str)
    }

    pub(crate) fn starting_with(&self, letter: char) -> impl Iterator<Item = &str> {
        self.words
            .range(letter.to_string()..)
            .take_while(move |(word, _)| word.starts_with(letter))
            .map(|(word, _)| word.as_str())
    }

    pub fn frequency(&self, word: &str) -> u32 {
        self.words.get(word).copied().unwrap_or(0)
    }

    /// A count used to rank candidates. Context breaks ties in favor of
    /// words seen after `previous`; unseen pairs back off to unigram counts.
    pub fn score(&self, previous: Option<&str>, word: &str) -> u64 {
        let pair = previous
            .and_then(|prev| self.followers.get(prev))
            .and_then(|followers| followers.get(word))
            .copied()
            .unwrap_or(0);
        u64::from(self.frequency(word)) + 4 * u64::from(pair)
    }
}

pub fn starter_model(language: Language) -> &'static LanguageModel {
    static VI: LazyLock<LanguageModel> =
        LazyLock::new(|| LanguageModel::from_corpus(include_str!("../data/vi.txt")));
    static EN: LazyLock<LanguageModel> =
        LazyLock::new(|| LanguageModel::from_corpus(include_str!("../data/en.txt")));
    match language {
        Language::Vietnamese => &VI,
        Language::English => &EN,
    }
}
