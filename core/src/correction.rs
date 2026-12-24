use crate::language::LanguageModel;
use unicode_normalization::UnicodeNormalization;

/// Corrects swapped neighbors and missing or extra repeated letters. Preserve
/// known words, short tokens and anything outside the alphabet; do not guess on ties.
/// A capital first letter is kept. Acronyms and mixed case are left alone.
pub fn correction(model: &LanguageModel, typed: &str, learned: &[&str]) -> Option<String> {
    let mut rest = typed.chars();
    let first = rest.next()?;
    if !first.is_uppercase() {
        return lowercase_correction(model, typed, learned).map(str::to_owned);
    }
    if rest.any(char::is_uppercase) {
        return None;
    }
    let word = lowercase_correction(model, &typed.to_lowercase(), learned)?;
    let mut letters = word.chars();
    let capital = letters.next()?.to_uppercase();
    Some(capital.chain(letters).collect())
}

fn lowercase_correction<'a>(
    model: &'a LanguageModel,
    typed: &str,
    learned: &[&str],
) -> Option<&'a str> {
    if model.frequency(typed) > 0 || !typed.chars().all(char::is_alphabetic) {
        return None;
    }
    let input: Vec<_> = typed.chars().collect();
    if !(3..=32).contains(&input.len()) {
        return None;
    }
    // Probe only edits we permit, instead of scanning the entire dictionary.
    let mut candidates = std::collections::BTreeSet::new();
    let mut letters = input.clone();
    let mut probe = |chars: &[char]| {
        if let Some(word) = model.lookup(&chars.iter().collect::<String>()) {
            candidates.insert(word);
        }
    };
    for (i, &ch) in input.iter().enumerate() {
        letters.insert(i, ch);
        probe(&letters);
        letters.remove(i);
        if i == 0 {
            continue;
        }
        let prev = input[i - 1];
        if prev == ch {
            letters.remove(i);
            probe(&letters);
            letters.insert(i, ch);
        } else if (prev.is_ascii() && ch.is_ascii()) || !is_vowel(prev) || !is_vowel(ch) {
            letters.swap(i - 1, i);
            probe(&letters);
            letters.swap(i - 1, i);
        }
    }
    let mut candidates = candidates.into_iter();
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

fn is_vowel(ch: char) -> bool {
    matches!(
        std::iter::once(ch).nfd().next(),
        Some('a' | 'e' | 'i' | 'o' | 'u' | 'y')
    )
}
