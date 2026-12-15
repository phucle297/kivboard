use crate::language::LanguageModel;
use unicode_normalization::UnicodeNormalization;

/// Corrects swapped neighbors and missing or extra repeated letters. Preserve
/// known words, short tokens and anything outside the alphabet; do not guess on ties.
pub fn correction<'a>(model: &'a LanguageModel, typed: &str, learned: &[&str]) -> Option<&'a str> {
    if model.frequency(typed) > 0 || !typed.chars().all(char::is_alphabetic) {
        return None;
    }
    let input: Vec<_> = typed.chars().collect();
    if !(3..=32).contains(&input.len()) {
        return None;
    }
    let mut candidates = model.words().filter(|word| {
        let letters: Vec<_> = word.chars().collect();
        likely_typo(&input, &letters)
    });
    let first = candidates.next()?;
    let score = |word| model.frequency(word) + u32::from(learned.contains(&word));
    let mut best = (first, score(first));
    let mut tied = false;
    for candidate in candidates {
        let rank = score(candidate);
        if rank == best.1 {
            tied = true;
        }
        if rank > best.1 {
            best = (candidate, rank);
            tied = false;
        }
    }
    (!tied).then_some(best.0)
}

fn likely_typo<'a>(mut a: &'a [char], mut b: &'a [char]) -> bool {
    if a.len() > b.len() {
        std::mem::swap(&mut a, &mut b);
    }
    let first = a.iter().zip(b).position(|(a, b)| a != b).unwrap_or(a.len());
    match b.len() - a.len() {
        1 => first > 0 && b[first] == b[first - 1] && a[first..] == b[first + 1..],
        0 if first + 1 < a.len() => {
            let (left, right) = (a[first], a[first + 1]);
            // Swapping accented vowels can turn one valid Vietnamese word into another.
            left == b[first + 1]
                && right == b[first]
                && a[first + 2..] == b[first + 2..]
                && ((left.is_ascii() && right.is_ascii()) || !is_vowel(left) || !is_vowel(right))
        }
        _ => false,
    }
}

fn is_vowel(ch: char) -> bool {
    matches!(std::iter::once(ch).nfd().next(), Some('a' | 'e' | 'i' | 'o' | 'u' | 'y'))
}
