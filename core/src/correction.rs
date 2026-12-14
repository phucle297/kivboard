use crate::language::LanguageModel;

/// Replaces only a uniquely ranked one-edit candidate. Preserve known words, short
/// tokens and anything outside the alphabet; do not guess on ties.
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
        one_edit(&input, &letters)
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

fn one_edit<'a>(mut a: &'a [char], mut b: &'a [char]) -> bool {
    if a.len() > b.len() {
        std::mem::swap(&mut a, &mut b);
    }
    let first = a.iter().zip(b).position(|(a, b)| a != b).unwrap_or(a.len());
    match b.len() - a.len() {
        1 => a[first..] == b[first + 1..],
        0 if first < a.len() => {
            a[first + 1..] == b[first + 1..]
                || (first + 1 < a.len()
                    && a[first] == b[first + 1]
                    && a[first + 1] == b[first]
                    && a[first + 2..] == b[first + 2..])
        }
        _ => false,
    }
}
