//! Which letter key tends to follow the last two keys of the current word.
//! This only nudges taps near a key edge, so letter counts are enough.

use unicode_normalization::UnicodeNormalization;

const START: usize = 26;

/// Log probabilities for the 26 letter keys after every pair of keys.
pub struct NextLetter(Vec<[f32; 26]>);

fn slot(older: usize, last: usize) -> usize {
    older * (START + 1) + last
}

/// Physical Telex keys for one word: the tone key last, the tone key right
/// after its vowel, and the unaccented spelling that VNI and chat share.
pub fn telex_spellings(word: &str) -> [String; 3] {
    let [mut last, mut inline, mut plain] = [const { String::new() }; 3];
    let mut tone = None;
    for letter in word.chars() {
        if letter == 'đ' {
            last.push_str("dd");
            inline.push_str("dd");
            plain.push('d');
            continue;
        }
        let mut base = letter;
        let mut mark = None;
        let mut key = None;
        for part in std::iter::once(letter).nfd() {
            match part {
                '\u{302}' => mark = Some(base),
                '\u{306}' | '\u{31b}' => mark = Some('w'),
                '\u{301}' => key = Some('s'),
                '\u{300}' => key = Some('f'),
                '\u{309}' => key = Some('r'),
                '\u{303}' => key = Some('x'),
                '\u{323}' => key = Some('j'),
                _ => base = part,
            }
        }
        plain.push(base);
        last.push(base);
        last.extend(mark);
        inline.push(base);
        inline.extend(mark);
        inline.extend(key);
        tone = tone.or(key);
    }
    last.extend(tone);
    // One W marks both letters of ươ.
    [
        last.replace("uwow", "uow"),
        inline.replace("uwow", "uow"),
        plain,
    ]
}

impl NextLetter {
    /// Counts key pairs and triples in lowercase words with their frequencies.
    pub fn new<'a>(words: impl Iterator<Item = (&'a str, u32)>, vietnamese: bool) -> Self {
        let mut triples = vec![[0f32; 26]; (START + 1) * (START + 1)];
        let mut add = |keys: &str, count: f32| {
            if !keys.bytes().all(|key| key.is_ascii_lowercase()) {
                return;
            }
            let (mut older, mut last) = (START, START);
            for key in keys.bytes() {
                let key = usize::from(key - b'a');
                triples[slot(older, last)][key] += count;
                (older, last) = (last, key);
            }
        };
        for (word, count) in words {
            if vietnamese {
                for (keys, share) in telex_spellings(word).iter().zip([0.5, 0.25, 0.25]) {
                    add(keys, share * count as f32);
                }
            } else {
                add(word, count as f32);
            }
        }
        let mut pairs = [[0f32; 26]; START + 1];
        for (i, counts) in triples.iter().enumerate() {
            for (sum, count) in pairs[i % (START + 1)].iter_mut().zip(counts) {
                *sum += count;
            }
        }
        for (i, counts) in triples.iter_mut().enumerate() {
            let pair = &pairs[i % (START + 1)];
            let (seen, common) = (counts.iter().sum::<f32>(), pair.iter().sum::<f32>());
            for (count, pair) in counts.iter_mut().zip(pair) {
                // Lean on the last key alone until the pair is well sampled.
                // Always leave room for names and slang.
                let backoff = (pair + 1.) / (common + 26.);
                let p = (*count + 50. * backoff) / (seen + 50.);
                *count = (0.95 * p + 0.05 / 26.).ln();
            }
        }
        Self(triples)
    }

    /// `typed` holds the keys of the current word so far. Accents are ignored
    /// for VNI. Returns `None` at the start of a word or after another character.
    pub fn after(&self, typed: &str) -> Option<&[f32; 26]> {
        let mut keys = typed.nfd().filter_map(|c| match c {
            'đ' | 'Đ' => Some(Some(3)),
            c if unicode_normalization::char::is_combining_mark(c) => None,
            c if c.is_ascii_alphabetic() => {
                Some(Some(usize::from(c.to_ascii_lowercase() as u8 - b'a')))
            }
            _ => Some(None),
        });
        let (mut older, mut last) = (START, keys.next()??);
        for key in keys {
            (older, last) = (last, key?);
        }
        Some(&self.0[slot(older, last)])
    }
}
