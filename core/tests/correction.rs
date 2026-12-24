use kivboard_core::{correction::correction, language::LanguageModel};

#[test]
fn fixes_a_transposition_but_preserves_known_words_and_ambiguity() {
    let model = LanguageModel::from_corpus("hello world\nhello again\na cat\na car");
    assert_eq!(correction(&model, "hlelo", &[]), Some("hello".into()));
    assert_eq!(correction(&model, "helo", &[]), Some("hello".into()));
    assert_eq!(correction(&model, "helllo", &[]), Some("hello".into()));
    assert_eq!(correction(&model, "world", &[]), None);
    assert_eq!(correction(&model, "cap", &[]), None);
    assert_eq!(correction(&model, "@helo", &[]), None);
    assert_eq!(correction(&model, "he", &[]), None);
}

#[test]
fn learned_dictionary_word_breaks_a_tie_without_rewriting_known_words() {
    let model = LanguageModel::from_corpus("a cat\nan atc");
    assert_eq!(correction(&model, "act", &[]), None);
    assert_eq!(correction(&model, "act", &["cat"]), Some("cat".into()));
    assert_eq!(correction(&model, "act", &["atc", "cat"]), None);
    assert_eq!(correction(&model, "cat", &["atc"]), None);
}

#[test]
fn preserves_unlisted_words_near_entries_in_the_bundled_dictionaries() {
    for (corpus, words) in [
        (include_str!("../data/en.txt"), &["wash", "spare"][..]),
        (
            include_str!("../data/vi.txt"),
            &[
                "chị",
                "thường",
                "thư",
                "viện",
                "mua",
                "nấu",
                "khoá",
                "cửa",
                "bản",
                "thảo",
                "nhiều",
                "gói",
            ][..],
        ),
    ] {
        let model = LanguageModel::from_corpus(corpus);
        for word in words {
            assert_eq!(correction(&model, word, &[]), None, "{word}");
        }
    }
}

#[test]
fn keeps_a_sentence_capital_but_leaves_acronyms_and_mixed_case_alone() {
    let model = LanguageModel::from_corpus("the hello");
    assert_eq!(correction(&model, "Teh", &[]), Some("The".into()));
    assert_eq!(correction(&model, "Hlelo", &[]), Some("Hello".into()));
    for word in ["The", "TEH", "tEh", "HlelO", ""] {
        assert_eq!(correction(&model, word, &[]), None, "{word}");
    }
}
