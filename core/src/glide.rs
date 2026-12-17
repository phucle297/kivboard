use crate::language::LanguageModel;

/// Ranks English dictionary words against ordered key-center visits. Repeated
/// letters share one visit, and at most two incidental middle visits are allowed.
pub fn decode_glide<'a>(model: &'a LanguageModel, visits: &str) -> Option<&'a str> {
    let path = visits.as_bytes();
    if !(3..=32).contains(&path.len()) || !path.iter().all(u8::is_ascii_lowercase) {
        return None;
    }
    let mut best = None;
    let mut tied = false;
    for word in model.starting_with(char::from(path[0])) {
        if word.as_bytes().last() != path.last() {
            continue;
        }
        let mut keys = word.as_bytes().to_vec();
        keys.dedup();
        if keys.len() < 3
            || keys.len() > path.len()
            || path.len() - keys.len() > 2
            || keys.first() != path.first()
            || keys.last() != path.last()
        {
            continue;
        }
        let mut visited = path[1..path.len() - 1].iter();
        if !keys[1..keys.len() - 1]
            .iter()
            .all(|key| visited.any(|visit| visit == key))
        {
            continue;
        }
        let rank = (keys.len(), model.frequency(word));
        match best {
            Some((_, prior)) if rank == prior => tied = true,
            Some((_, prior)) if rank < prior => (),
            _ => {
                best = Some((word, rank));
                tied = false;
            }
        }
    }
    if tied {
        None
    } else {
        best.map(|(word, _)| word)
    }
}
