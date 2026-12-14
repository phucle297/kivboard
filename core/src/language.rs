//! Offline unigram and bigram counts from KivBoard's small starter corpus.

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
    followers: BTreeMap<String, BTreeMap<String, u32>>,
}

impl LanguageModel {
    /// Builds counts from NFC lowercase alphabetic tokens, with no context
    /// across punctuation or lines. Vietnamese counts space-delimited syllables.
    pub fn from_corpus(corpus: &str) -> Self {
        let mut model = Self::default();
        for sentence in corpus.split(['\n', '.', '!', '?', ',', ';', ':']) {
            let mut previous = None;
            for token in sentence.split_whitespace() {
                let normalized: String = token.to_lowercase().nfc().collect();
                if !normalized.chars().all(char::is_alphabetic) {
                    previous = None;
                    continue;
                }
                *model.words.entry(normalized.clone()).or_default() += 1;
                if let Some(previous) = previous {
                    *model
                        .followers
                        .entry(previous)
                        .or_default()
                        .entry(normalized.clone())
                        .or_default() += 1;
                }
                previous = Some(normalized);
            }
        }
        model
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
