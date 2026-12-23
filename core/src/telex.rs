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
    let normalized: String = composing.nfc().collect();
    match event {
        KeyEvent::InsertText(text) if text.len() == 1 && text.is_ascii() => {
            let mut state = Telex::from_text(&normalized);
            state.push(text.as_bytes()[0] as char);
            Some(EditAction::SetComposition(state.render()))
        }
        KeyEvent::Backspace if !normalized.is_empty() => {
            let mut state = Telex::from_text(&normalized);
            state.letters.pop();
            state.reposition();
            Some(EditAction::SetComposition(state.render()))
        }
        _ => handle_key(&normalized, event),
    }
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

fn accented(base: char, tone: usize) -> char {
    VOWELS.iter().find(|row| row[0] == base).unwrap()[tone]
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

/// Replay the current word's physical keys. Identical displayed text can have
/// different origins (standalone w and uw both display ư). No dictionary is
/// consulted and nothing survives a word boundary.
#[must_use]
pub fn telex_word(keys: &str) -> String {
    let mut state = Telex::default();
    for key in keys.chars() {
        state.push(key);
    }
    state.render()
}

#[derive(Default)]
struct Telex {
    letters: Vec<char>,
    upper: Vec<bool>,
    shortcut: Option<char>,
}

fn onset(s: &str) -> bool {
    const INITIALS: &str =
        "b c ch d đ dz g gh gi h k kh l m n ng ngh nh p ph q qu r s t th tr v x z";
    s.is_empty()
        || INITIALS
            .split_ascii_whitespace()
            .any(|initial| initial == s)
}

// Each final consonant restricts the preceding vowel group. Include
// intermediate spellings (tie, uo, uye) for marks typed after the final.
fn rhyme(vowels: &str, end: &str) -> bool {
    let allowed = match end {
        "" | "h" | "z" => concat!(
            "a ă â e ê i o ô ơ u ư y ai ao au ay âu ây eo eu êu ia ie iê ",
            "iu oa oă oe oi ôi ơi ua ưa uâ ue uê ui uo uô ươ uơ uu ưu uy ưi ưo ye yê ",
            "ieu iêu oai oay oeo uay uây uoi uou ươu uôi ươi uơi uya uye uyê uyu ưoi ưou yeu yêu ",
        ),
        "c" => "a ă â e ê i o ô u ư ie iê oa oă ue uê uo uô ươ uy",
        "ch" | "nh" => "a e ê i oa ue uê uy",
        "m" => "a ă â e ê i o ô ơ u ư ie iê oa oă uo uô ươ ye yê",
        "n" => "a ă â e ê i o ô ơ u ư ie iê oa oă oe ua uâ ue uê uo uô ươ uy ye yê uye uyê",
        "ng" => "a ă â e o ô u ư ie iê oa oă ua uâ uo uô ươ ye yê",
        "p" => "a ă â e ê i o ô ơ u ie iê oa uo ươ uy ye",
        "t" => "a ă â e ê i o ô ơ u ư y ie iê oa oă oe ua uâ uo uô ươ uy ye yê uye uyê",
        _ => return false,
    };
    allowed
        .split_ascii_whitespace()
        .any(|group| group == vowels)
}

struct Syllable {
    start: usize,
    vowels: String,
    end: String,
    tone: usize,
}

impl Syllable {
    fn parse(letters: &[char]) -> Option<Self> {
        if letters.len() > 8 {
            return None;
        }
        let mut group = nucleus(letters);
        // In giêng the i is part of iê. Elsewhere gi before a vowel
        // is an initial, while the i in gì and gìn bears the tone.
        if letters.starts_with(&['g', 'i'])
            && group.start == 2
            && vowel(letters[group.start]).is_some_and(|(base, _)| base == 'ê')
        {
            group.start = 1;
        }
        if group.is_empty() {
            return None;
        }
        let initial: String = letters[..group.start].iter().collect();
        let mut vowels = String::new();
        let mut tone = 0;
        for &c in &letters[group.clone()] {
            let (base, mark) = vowel(c)?;
            vowels.push(base);
            tone = tone.max(mark);
        }
        let end: String = letters[group.end..].iter().collect();
        if !onset(&initial)
            || !rhyme(&vowels, &end)
            || initial == "g" && vowels == "i" && !matches!(end.as_str(), "" | "n")
            || initial == "k" && !vowels.starts_with(['e', 'ê', 'i', 'y'])
            || initial == "q" && vowels == "u"
        {
            return None;
        }
        Some(Self {
            start: group.start,
            vowels,
            end,
            tone,
        })
    }

    fn write(&self, letters: &mut [char]) {
        let n = self.vowels.chars().count();
        let target = self
            .vowels
            .chars()
            .enumerate()
            .filter(|(_, c)| matches!(c, 'ê' | 'ô' | 'ơ' | 'ă' | 'â' | 'ư'))
            .map(|(i, _)| i)
            .last()
            .unwrap_or(match n {
                1 => 0,
                2 if self.end.is_empty() => 0,
                _ => 1,
            });
        for (i, base) in self.vowels.chars().enumerate() {
            letters[self.start + i] = if i == target {
                accented(base, self.tone)
            } else {
                base
            };
        }
    }

    fn modify(&mut self, key: char, initial: &[char]) -> Option<bool> {
        if let Some(tone) = "zsfrxj".find(key) {
            if (tone == 0 && self.tone == 0)
                || matches!(self.end.as_str(), "c" | "ch" | "p" | "t") && matches!(tone, 2..=4)
            {
                return None;
            }
            let undo = self.tone == tone;
            self.tone = if undo { 0 } else { tone };
            return Some(undo);
        }
        let mut bases: Vec<_> = self.vowels.chars().collect();
        let (i, plain, marked) = match key {
            'a' => (
                bases.iter().position(|c| matches!(c, 'a' | 'â' | 'ă'))?,
                'a',
                'â',
            ),
            'e' => (bases.iter().position(|c| matches!(c, 'e' | 'ê'))?, 'e', 'ê'),
            'o' => (
                bases.iter().position(|c| matches!(c, 'o' | 'ô' | 'ơ'))?,
                'o',
                'ô',
            ),
            'w' if self.vowels.starts_with("uo")
                || self.vowels.starts_with("uô")
                || self.vowels.starts_with("ưo")
                || self.vowels.starts_with("ươ")
                || self.vowels.starts_with("uơ") =>
            {
                let undo = self.vowels.starts_with("ươ");
                let partial = initial == ['t', 'h']
                    && self.end.is_empty()
                    && matches!(self.vowels.as_str(), "uo" | "uô");
                bases[0] = if undo || partial { 'u' } else { 'ư' };
                bases[1] = if undo { 'o' } else { 'ơ' };
                self.vowels = bases.into_iter().collect();
                return Some(undo);
            }
            'w' => match bases.as_slice() {
                ['a' | 'ă' | 'â'] => (0, 'a', 'ă'),
                ['o', 'a' | 'ă'] => (1, 'a', 'ă'),
                ['o' | 'ô' | 'ơ', ..] => (0, 'o', 'ơ'),
                ['u' | 'ư', ..] => (0, 'u', 'ư'),
                _ => return None,
            },
            _ => return None,
        };
        let undo = bases[i] == marked;
        bases[i] = if undo { plain } else { marked };
        if key == 'o' && i == 1 && bases[0] == 'ư' {
            bases[0] = 'u';
        }
        let changed: String = bases.into_iter().collect();
        if !undo && !rhyme(&changed, &self.end) {
            return None;
        }
        self.vowels = changed;
        Some(undo)
    }
}

impl Telex {
    // When the original spelling isn't available, treat a standalone
    // horned u as the w shortcut. Raw keys distinguish uw from w.
    fn from_text(text: &str) -> Self {
        let mut state = Self {
            letters: text
                .chars()
                .map(|c| c.to_lowercase().next().unwrap())
                .collect(),
            upper: text.chars().map(char::is_uppercase).collect(),
            shortcut: None,
        };
        if let Some((&last, initial)) = state.letters.split_last()
            && vowel(last).is_some_and(|(base, _)| base == 'ư')
            && onset(&initial.iter().collect::<String>())
        {
            state.shortcut = Some(if text.ends_with(char::is_uppercase) {
                'W'
            } else {
                'w'
            });
        }
        state
    }

    fn render(self) -> String {
        self.letters
            .into_iter()
            .zip(self.upper)
            .map(|(letter, upper)| {
                if upper {
                    letter.to_uppercase().next().unwrap()
                } else {
                    letter
                }
            })
            .collect()
    }

    fn reposition(&mut self) {
        if let Some(syllable) = Syllable::parse(&self.letters) {
            syllable.write(&mut self.letters);
        }
    }

    fn add(&mut self, key: char) {
        self.letters.push(key.to_lowercase().next().unwrap());
        self.upper.push(key.is_uppercase());
    }

    fn push(&mut self, key: char) {
        let lower = key.to_ascii_lowercase();
        let shortcut = self.shortcut.take();
        let len = self.letters.len();
        let shape = Syllable::parse(&self.letters);
        if lower == 'd' && len > 0 {
            // A final d can modify an earlier initial, or a d immediately
            // after another consonant can start a new cluster.
            let index = if shape.is_some() || len == 1 {
                0
            } else {
                len - 1
            };
            if matches!(self.letters[index], 'd' | 'đ')
                && (index == 0 || vowel(self.letters[index - 1]).is_none())
            {
                let undo = self.letters[index] == 'đ';
                self.letters[index] = if undo { 'd' } else { 'đ' };
                if undo {
                    self.add(key);
                }
                return;
            }
        }
        // A tone entered on gi moves when the following vowel arrives.
        if let ['g', i] = self.letters.as_mut_slice()
            && let Some(('i', tone)) = vowel(*i)
            && lower != 'i'
            && (vowel(lower).is_some() || lower == 'w')
        {
            *i = 'i';
            let base = if lower == 'w' {
                self.shortcut = Some(key);
                'ư'
            } else {
                lower
            };
            self.letters.push(accented(base, tone));
            self.upper.push(key.is_uppercase());
            return;
        }
        if lower == 'w' && len <= 3 && onset(&self.letters.iter().collect::<String>()) {
            self.shortcut = Some(key);
            self.add(if key.is_uppercase() { 'Ư' } else { 'ư' });
            return;
        }
        if let Some(mut syllable) = shape {
            if let Some(undo) = syllable.modify(lower, &self.letters[..syllable.start]) {
                if undo && shortcut == Some(key) && syllable.start + 1 == len {
                    self.letters[len - 1] = lower;
                } else {
                    syllable.write(&mut self.letters);
                    if undo {
                        self.add(key);
                    } else if "zsfrxj".contains(lower) {
                        self.shortcut = shortcut;
                    }
                }
                return;
            }
            if matches!(lower, 'c' | 'm' | 'n' | 'p' | 't' | 'h' | 'z')
                && matches!(syllable.vowels.as_str(), "ưo" | "uơ")
            {
                syllable.vowels = "ươ".into();
                syllable.write(&mut self.letters);
            }
        }
        self.add(key);
        self.reposition();
    }
}
