//! Telex for one keyboard-owned Vietnamese word, with NFC output.

use crate::{EditAction, KeyEvent, handle_key};
use unicode_normalization::UnicodeNormalization;

// Unmarked, sắc, huyền, hỏi, ngã, nặng.
const VOWELS: [[char; 6]; 12] = [
    ['a', 'á', 'à', 'ả', 'ã', 'ạ'],
    ['ă', 'ắ', 'ằ', 'ẳ', 'ẵ', 'ặ'],
    ['â', 'ấ', 'ầ', 'ẩ', 'ẫ', 'ậ'],
    ['e', 'é', 'è', 'ẻ', 'ẽ', 'ẹ'],
    ['ê', 'ế', 'ề', 'ể', 'ễ', 'ệ'],
    ['i', 'í', 'ì', 'ỉ', 'ĩ', 'ị'],
    ['o', 'ó', 'ò', 'ỏ', 'õ', 'ọ'],
    ['ô', 'ố', 'ồ', 'ổ', 'ỗ', 'ộ'],
    ['ơ', 'ớ', 'ờ', 'ở', 'ỡ', 'ợ'],
    ['u', 'ú', 'ù', 'ủ', 'ũ', 'ụ'],
    ['ư', 'ứ', 'ừ', 'ử', 'ữ', 'ự'],
    ['y', 'ý', 'ỳ', 'ỷ', 'ỹ', 'ỵ'],
];

/// Applies Telex keys while preserving case. Kotlin commits at word boundaries
/// and only calls this function for fields where composing is allowed.
#[must_use]
pub fn handle_telex(composing: &str, event: KeyEvent<'_>) -> Option<EditAction> {
    // A word-initial w normally renders as ư. Once escaped to a literal
    // w, keep the rest of this composition literal, including after deletion.
    if composing.starts_with(['w', 'W']) {
        return handle_key(composing, event);
    }
    let normalized: String = composing.nfc().collect();
    if let KeyEvent::InsertText(text) = event {
        if text.len() == 1 && text.as_bytes()[0].is_ascii_alphabetic() {
            let key = char::from(text.as_bytes()[0]);
            let case = normalized
                .chars()
                .map(char::is_uppercase)
                .chain([key.is_uppercase()]);
            let mut word: Vec<char> = normalized.chars().flat_map(char::to_lowercase).collect();
            append(&mut word, key.to_ascii_lowercase());
            for (letter, upper) in word.iter_mut().zip(case) {
                if upper {
                    *letter = letter.to_uppercase().next().unwrap();
                }
            }
            return Some(EditAction::SetComposition(word.into_iter().collect()));
        }
    }
    handle_key(&normalized, event)
}

/// Vietnamese number-key input. A digit without an eligible letter stays literal.
#[must_use]
pub fn handle_vni(composing: &str, event: KeyEvent<'_>) -> Option<EditAction> {
    let KeyEvent::InsertText(text) = event else {
        return handle_key(composing, event);
    };
    let mut word: Vec<char> = composing.nfc().flat_map(char::to_lowercase).collect();
    let range = nucleus(&word);
    let base = |i: usize| vowel(word[i]).unwrap().0;
    match text {
        "1" | "2" | "3" | "4" | "5" if !range.is_empty() => {
            for i in range {
                word[i] = vowel(word[i]).unwrap().0;
            }
            place_tone(&mut word, usize::from(text.as_bytes()[0] - b'0'));
        }
        "6" | "7" | "8" => {
            let shape = |c| match (text, c) {
                ("6", 'a') => Some('â'),
                ("6", 'e') => Some('ê'),
                ("6", 'o') => Some('ô'),
                ("7", 'o') => Some('ơ'),
                ("7", 'u') => Some('ư'),
                ("8", 'a') => Some('ă'),
                _ => None,
            };
            let Some(i) = range.clone().rev().find(|&i| shape(base(i)).is_some()) else {
                return handle_key(composing, event);
            };
            let tone = range
                .clone()
                .map(|j| vowel(word[j]).unwrap().1)
                .max()
                .unwrap();
            let pair = text == "7" && i > range.start && base(i) == 'o' && base(i - 1) == 'u';
            for j in range {
                word[j] = vowel(word[j]).unwrap().0;
            }
            word[i] = shape(word[i]).unwrap();
            if pair {
                word[i - 1] = 'ư';
            }
            place_tone(&mut word, tone);
        }
        "9" if word.first() == Some(&'d') => word[0] = 'đ',
        "0" if word.iter().any(|&c| vowel(c).is_some_and(|(_, t)| t != 0)) => {
            for c in &mut word {
                if let Some((base, _)) = vowel(*c) {
                    *c = base;
                }
            }
        }
        _ => return handle_key(composing, event),
    }
    for (c, original) in word.iter_mut().zip(composing.nfc()) {
        if original.is_uppercase() {
            *c = c.to_uppercase().next().unwrap();
        }
    }
    Some(EditAction::SetComposition(word.into_iter().collect()))
}

fn vowel(c: char) -> Option<(char, usize)> {
    VOWELS
        .iter()
        .find_map(|row| row.iter().position(|&v| v == c).map(|tone| (row[0], tone)))
}

/// Strong evidence that Telex marked a foreign word. Allow unfinished
/// syllables and unmarked results from explicit escapes such as `mass`.
#[must_use]
pub fn unlikely_vietnamese(word: &str) -> bool {
    if word.is_ascii() {
        return false;
    }
    let lowered = word.to_lowercase();
    let letters: Vec<_> = lowered.chars().collect();
    let group = nucleus(&letters);
    if !group.is_empty() {
        let onset = &letters[..group.start];
        let ending = &letters[group.end..];
        // Reject foreign clusters, not single unfinished Vietnamese prefixes.
        // A marked qu still has u in the first group until the next vowel.
        if onset.len() > 1
            && !matches!(
                onset,
                ['c', 'h']
                    | ['g', 'h' | 'i']
                    | ['k', 'h']
                    | ['n', 'g' | 'h']
                    | ['n', 'g', 'h']
                    | ['p', 'h']
                    | ['q', 'u']
                    | ['t', 'h' | 'r']
            )
        {
            return true;
        }
        if !matches!(
            ending,
            [] | ['c' | 'm' | 'n' | 'p' | 't'] | ['c', 'h'] | ['n', 'g' | 'h']
        ) {
            return true;
        }
        // "io" is not a Vietnamese nucleus. "gi" in "gió" is an onset.
        if let [a, b] = &letters[group]
            && vowel(*a).unwrap().0 == 'i'
            && vowel(*b).unwrap().0 == 'o'
        {
            return true;
        }
    }
    let mut previous = None;
    let mut past_vowels = false;
    for c in letters {
        let Some((base, _)) = vowel(c) else {
            past_vowels |= previous.is_some();
            continue;
        };
        // A second vowel group belongs to another syllable. Allow ưo
        // while typing ươ, alongside ưa, ưi and ưu.
        if past_vowels || previous == Some('ư') && !matches!(base, 'a' | 'i' | 'u' | 'o' | 'ơ') {
            return true;
        }
        previous = Some(base);
    }
    false
}

fn accented(base: char, tone: usize) -> char {
    VOWELS.iter().find(|row| row[0] == base).unwrap()[tone]
}

fn plain(base: char) -> char {
    match base {
        'ă' | 'â' => 'a',
        'ê' => 'e',
        'ô' | 'ơ' => 'o',
        'ư' => 'u',
        'đ' => 'd',
        _ => base,
    }
}

fn nucleus(word: &[char]) -> std::ops::Range<usize> {
    let end = word
        .iter()
        .rposition(|&c| vowel(c).is_some())
        .map_or(0, |i| i + 1);
    let mut start = word[..end]
        .iter()
        .rposition(|&c| vowel(c).is_none())
        .map_or(0, |i| i + 1);
    if start == 1 && end > 2 && matches!((word[0], word[1]), ('q', 'u') | ('g', 'i')) {
        start += 1;
    }
    start..end
}

fn place_tone(word: &mut [char], tone: usize) {
    let mut range = nucleus(word);
    if range.is_empty() || tone == 0 {
        return;
    }
    // A stretched ending (xíuuu) still has the nucleus of the original word.
    let closed = range.end < word.len();
    while range.len() > 1 && word[range.end - 1] == word[range.end - 2] {
        range.end -= 1;
    }
    let first = range.start;
    let last = range.end - 1;
    let preferred = range
        .clone()
        .rev()
        .find(|&i| matches!(word[i], 'ê' | 'ô' | 'ơ'));
    let target = preferred.unwrap_or(match range.len() {
        1 => first,
        2 if closed || matches!((word[first], word[last]), ('o', 'a' | 'e') | ('u', 'y')) => last,
        2 => first,
        _ => first + 1,
    });
    word[target] = accented(word[target], tone);
}

fn append(word: &mut Vec<char>, key: char) {
    // Once a repeated modifier escapes to a literal, repetition stays literal.
    if matches!(key, 's' | 'f' | 'r' | 'x' | 'j' | 'w') && word.last() == Some(&key) {
        word.push(key);
        return;
    }
    if key == 'w' {
        if word.last() == Some(&'ư') {
            *word.last_mut().unwrap() = 'w';
            return;
        }
        if nucleus(word).is_empty() {
            word.push('ư');
            return;
        }
    }
    if key == 'd' {
        match word.as_slice() {
            ['d'] => {
                word[0] = 'đ';
                return;
            }
            ['đ'] => {
                word[0] = 'd';
                word.push('d');
                return;
            }
            _ => {}
        }
    }
    if key == 'z' {
        let mut removed = false;
        for c in word.iter_mut() {
            let next = plain(vowel(*c).map_or(*c, |(base, _)| base));
            removed |= *c != next;
            *c = next;
        }
        if !removed {
            word.push('z');
        }
        return;
    }

    let range = nucleus(word);
    let mut tone = 0;
    let mut marked_at = None;
    for i in range.clone() {
        let (base, mark) = vowel(word[i]).unwrap();
        if mark != 0 {
            tone = mark;
            marked_at = Some(i);
            word[i] = base;
        }
    }
    if let Some(mark) = "sfrxj"
        .find(key)
        .filter(|_| !range.is_empty())
        .map(|i| i + 1)
    {
        if mark == tone {
            word.push(key);
        } else {
            place_tone(word, mark);
        }
        return;
    }

    if key == 'w' && range.len() >= 2 {
        let i = range.end - 2;
        match (word[i], word[i + 1]) {
            ('u', 'a') | ('ư', 'a') => {
                let repeated = word[i] == 'ư';
                word[i] = if repeated { 'u' } else { 'ư' };
                place_tone(word, tone);
                if repeated {
                    word.push(key);
                }
                return;
            }
            ('u', 'o') | ('ư', 'o') | ('u', 'ơ') => {
                word[i] = 'ư';
                word[i + 1] = 'ơ';
                place_tone(word, tone);
                return;
            }
            ('ư', 'ơ') => {
                word[i] = 'u';
                word[i + 1] = 'o';
                place_tone(word, tone);
                word.push(key);
                return;
            }
            _ => {}
        }
    }
    for i in range.clone().rev() {
        let (base, shaped) = match (key, word[i]) {
            ('a', 'a' | 'â') => ('a', 'â'),
            ('e', 'e' | 'ê') => ('e', 'ê'),
            ('o', 'o' | 'ô') => ('o', 'ô'),
            ('w', 'a' | 'ă') => ('a', 'ă'),
            ('w', 'o' | 'ơ') => ('o', 'ơ'),
            ('w', 'u' | 'ư') => ('u', 'ư'),
            _ => continue,
        };
        let repeated = word[i] == shaped;
        word[i] = if repeated { base } else { shaped };
        place_tone(word, tone);
        if repeated {
            word.push(key);
        }
        return;
    }

    word.push(key);
    if nucleus(word).start == range.start
        || range.start == 1 && nucleus(word).start == 2 && range.end == 2
    {
        place_tone(word, tone);
    } else if let Some(i) = marked_at {
        word[i] = accented(word[i], tone);
    }
}
