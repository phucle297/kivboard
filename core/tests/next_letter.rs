use kivboard_core::next_letter::{NextLetter, telex_spellings};
use kivboard_core::telex::telex_word;

fn likeliest(model: &NextLetter, typed: &str) -> char {
    let next = model.after(typed).unwrap();
    let best = (0..26)
        .max_by(|&a, &b| next[a].total_cmp(&next[b]))
        .unwrap();
    (b'a' + best as u8) as char
}

#[test]
fn spelled_telex_keys_produce_the_original_word() {
    for word in [
        "tiếng",
        "việt",
        "đường",
        "người",
        "được",
        "quyển",
        "ăn",
        "mưa",
    ] {
        let [last, inline, _] = telex_spellings(word);
        assert_eq!(telex_word(&last), word, "{last}");
        assert_eq!(telex_word(&inline), word, "{inline}");
    }
    assert_eq!(telex_spellings("đường")[2], "duong");
}

#[test]
fn follows_the_last_two_keys_and_ignores_accents_and_case() {
    let english = NextLetter::new([("the", 90), ("than", 60), ("queen", 5)].into_iter(), false);
    assert_eq!(likeliest(&english, "th"), 'e');
    assert_eq!(likeliest(&english, "Q"), 'u');
    let telex = NextLetter::new([("tiếng", 50), ("đi", 9)].into_iter(), true);
    assert_eq!(likeliest(&telex, "tie"), 'e');
    assert_eq!(likeliest(&telex, "tieeng"), 's');
    assert_eq!(telex.after("tiế"), telex.after("tie"));
    assert_eq!(telex.after("Đ"), telex.after("d"));
}

#[test]
fn every_key_stays_possible_and_unknown_context_gives_no_opinion() {
    let model = NextLetter::new([("queen", u32::MAX), ("don't", 7)].into_iter(), false);
    for typed in ["q", "zx", "qu"] {
        let next = model.after(typed).unwrap();
        assert!(
            next.iter()
                .all(|p| p.is_finite() && *p >= (0.05f32 / 26.).ln())
        );
        assert!((next.iter().map(|p| p.exp()).sum::<f32>() - 1.).abs() < 0.01);
    }
    for typed in ["", "a1", "don'", "é9"] {
        assert!(model.after(typed).is_none(), "{typed}");
    }
}
