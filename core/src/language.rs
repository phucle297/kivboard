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
    followers: BTreeMap<String, BTreeMap<String, u32>>,
}

impl LanguageModel {
    /// Builds counts from NFC lowercase alphabetic tokens, with no context
    /// across punctuation or lines. Vietnamese counts space-delimited syllables.
    pub fn from_corpus(corpus: &str) -> Self {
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
                        *model.followers.entry(format!("{first} {prev}"))
                            .or_default().entry(normalized.clone()).or_default() += 1;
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
        for word in model.words.keys() {
            let plain: String = word.nfd()
                .filter(|&c| !unicode_normalization::char::is_combining_mark(c))
                .map(|c| if c == 'đ' { 'd' } else { c })
                .collect();
            if plain != *word {
                model.prefixes.entry(plain).or_default().push(word.clone());
            }
            model.prefixes.entry(word.clone()).or_default().push(word.clone());
        }
        model
    }

    /// Return up to two completions, also matching unaccented Vietnamese input.
    pub fn completions(&self, typed: &str) -> Vec<String> {
        if typed.is_empty() || typed.len() > 96 {
            return Vec::new();
        }
        let prefix = typed.to_lowercase();
        let mut matches = Vec::new();
        for (word, entries) in self.prefixes.range(prefix.clone()..) {
            if !word.starts_with(&prefix) {
                break;
            }
            for candidate in entries {
                if *candidate != prefix {
                    matches.push(candidate);
                }
            }
        }
        matches.sort_unstable_by_key(|word| (std::cmp::Reverse(self.frequency(word)), *word));
        matches.dedup();
        matches.into_iter().take(2).map(|word| {
            if typed.chars().all(char::is_uppercase) && typed.chars().count() > 1 {
                word.to_uppercase()
            } else if typed.starts_with(char::is_uppercase) {
                let mut chars = word.chars();
                chars.next().unwrap().to_uppercase().chain(chars).collect()
            } else {
                word.clone()
            }
        }).collect()
    }

    /// Prefer the last two tokens, then back off to the last token. Never
    /// surface an unrelated global suggestion for an unknown context.
    pub fn predict(&self, context: &str) -> Vec<&str> {
        let normalized: String = context.to_lowercase().nfc().collect();
        let Some(last) = normalized.split_whitespace().next_back() else {
            return Vec::new();
        };
        let Some(options) = self.followers.get(last) else {
            return Vec::new();
        };
        let specific = self.followers.get(&normalized);
        let mut ranked: Vec<_> = options.iter().collect();
        ranked.sort_unstable_by_key(|(word, count)| {
            let exact = specific.and_then(|map| map.get(*word)).copied().unwrap_or(0);
            (std::cmp::Reverse((exact, **count, self.frequency(word))), *word)
        });
        ranked.into_iter().take(3).map(|(word, _)| word.as_str()).collect()
    }

    pub(crate) fn lookup(&self, word: &str) -> Option<&str> {
        self.words.get_key_value(word).map(|(key, _)| key.as_str())
    }

    /// Iterates over normalized dictionary entries in stable order.
    pub fn words(&self) -> impl Iterator<Item = &str> {
        self.words.keys().map(String::as_str)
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
