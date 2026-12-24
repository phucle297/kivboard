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
    followers: BTreeMap<String, Vec<(String, u32)>>,
    tiny: Option<crate::tiny::Tiny>,
}

impl LanguageModel {
    pub fn with_tiny(mut self, bytes: &[u8]) -> Self {
        self.tiny = crate::tiny::Tiny::load(bytes);
        self
    }

    fn transition(&mut self, key: String, word: &str) -> &mut u32 {
        let list = self.followers.entry(key).or_default();
        let idx = list.iter().position(|(w, _)| w == word).unwrap_or_else(|| {
            list.push((word.to_owned(), 0));
            list.len() - 1
        });
        &mut list[idx].1
    }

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
                        *model.transition(format!("{first} {prev}"), &normalized) += 1;
                    }
                    *model.transition(prev.clone(), &normalized) += 1;
                }
                older = previous.replace(normalized);
            }
        }
        if !counts.is_empty() {
            for count in model.words.values_mut() {
                *count *= 20;
            }
            for options in model.followers.values_mut() {
                for (_, count) in options.iter_mut() {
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
                Some((key, word)) if !word.is_empty() => model.transition(key.to_owned(), word),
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
        }
        for list in model.followers.values_mut() {
            list.shrink_to_fit();
        }
        // Index only accent aliases separately. The main dictionary already
        // supports ordered prefix lookups and owns every original spelling.
        let originals = model.words.keys().map(|w| (w, std::slice::from_ref(w)));
        let aliases = model.prefixes.iter().map(|(k, v)| (k, v.as_slice()));
        for (key, words) in originals.chain(aliases) {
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
        self.complete_using(typed, &self.predict(context))
    }

    pub fn complete_using(&self, typed: &str, likely: &[&str]) -> Vec<String> {
        if typed.is_empty() || typed.len() > 96 {
            return Vec::new();
        }
        let prefix: String = typed.to_lowercase().nfc().collect();
        let mut matches = Vec::new();
        if let Some(best) = self.short.get(&prefix) {
            matches.extend(best.iter().map(String::as_str));
        } else {
            // Only two regular spellings can win. Keep their counts from
            // the range scan instead of sorting and looking up every match.
            let mut best = [("", 0u32); 2];
            for (word, &count) in self.words.range(prefix.clone()..) {
                if !word.starts_with(&prefix) {
                    break;
                }
                if *word != prefix && count > best[1].1 {
                    if count > best[0].1 {
                        best[1] = best[0];
                        best[0] = (word.as_str(), count);
                    } else {
                        best[1] = (word.as_str(), count);
                    }
                }
            }
            matches.extend(best.into_iter().filter(|(_, n)| *n > 0).map(|(w, _)| w));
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
        for &word in likely {
            if word != prefix
                && (word.starts_with(&prefix)
                    || (!word.is_ascii()
                        && word
                            .nfd()
                            .filter(|&c| !unicode_normalization::char::is_combining_mark(c))
                            .map(|c| if c == 'đ' { 'd' } else { c })
                            .collect::<String>()
                            .starts_with(&prefix)))
            {
                matches.push(word);
            }
        }
        // Prefer a complete accent restoration over a longer unrelated word.
        // Contextual matches still take priority.
        let exact = if prefix.len() >= 3 && prefix.is_ascii() && !self.prefixes.is_empty() {
            self.prefixes.get(&prefix)
        } else {
            None
        };
        matches.sort_unstable_by_key(|word| {
            (
                likely.iter().position(|w| w == word).unwrap_or(3),
                !exact.is_some_and(|entries| entries.iter().any(|w| w == word)),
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
        let mut tokens = normalized.split_whitespace().rev();
        let Some(last) = tokens.next() else {
            return vec![];
        };
        let previous = tokens.next();
        let options = self.followers.get(last).map_or(&[][..], Vec::as_slice);
        let specific = previous
            .and_then(|p| self.followers.get(&format!("{p} {last}")))
            .map_or(&[][..], Vec::as_slice);
        let mut candidates = Vec::with_capacity(options.len() + specific.len());
        for (w, n) in options {
            candidates.push((w.as_str(), *n, 0));
        }
        for (w, n) in specific {
            if let Some(item) = candidates.iter_mut().find(|item| item.0 == w) {
                item.2 = *n;
            } else {
                candidates.push((w.as_str(), 0, *n));
            }
        }
        if let Some(net) = self
            .tiny
            .as_ref()
            .filter(|_| previous.is_some() && self.words.contains_key(last))
        {
            // A dictionary-only token maps to UNK. Without any observed
            // follower the classifier would be guessing from a generic tail.
            if candidates.is_empty()
                && !normalized
                    .split_whitespace()
                    .rev()
                    .take(6)
                    .any(|w| net.knows(w))
            {
                return vec![];
            }
            let h = net.encode(&normalized);
            // Preserve reliable local phrases. Use attention to break close
            // races, correcting for the classifier's common-word bias.
            let mut ranked: Vec<_> = candidates
                .iter()
                .map(|&(word, pair, exact)| {
                    let freq = self.frequency(word);
                    let neural = net.logit(&h, word).map_or(0., |logit| {
                        (logit - (freq as f32 + 1.).ln() + 5.).clamp(-4., 4.)
                    });
                    let score = (pair as f32 + 1.).ln() + 0.35 * neural;
                    (word, exact, score, freq)
                })
                .collect();
            ranked.sort_unstable_by(|a, b| {
                b.1.cmp(&a.1)
                    .then(b.2.total_cmp(&a.2))
                    .then(b.3.cmp(&a.3))
                    .then(a.0.cmp(b.0))
            });
            let mut result: Vec<_> = ranked.into_iter().take(3).map(|item| item.0).collect();
            if result.len() < 3 {
                net.fill(&h, &mut result);
            }
            return result;
        }
        candidates.sort_unstable_by(|a, b| {
            b.2.cmp(&a.2)
                .then(b.1.cmp(&a.1))
                .then_with(|| self.frequency(b.0).cmp(&self.frequency(a.0)))
                .then(a.0.cmp(b.0))
        });
        candidates.into_iter().take(3).map(|c| c.0).collect()
    }

    pub(crate) fn lookup(&self, word: &str) -> Option<&str> {
        self.words.get_key_value(word).map(|(key, _)| key.as_str())
    }

    /// Iterates over normalized dictionary entries in stable order.
    pub fn words(&self) -> impl Iterator<Item = &str> {
        self.words.keys().map(String::as_str)
    }

    /// Dictionary entries with their counts, in stable order.
    pub fn counts(&self) -> impl Iterator<Item = (&str, u32)> {
        self.words
            .iter()
            .map(|(word, &count)| (word.as_str(), count))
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
            .and_then(|followers| followers.iter().find(|(w, _)| w == word))
            .map(|(_, n)| *n)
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
