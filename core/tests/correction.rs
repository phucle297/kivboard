use kivboard_core::{correction::correction, language::LanguageModel};

#[test]
fn fixes_a_transposition_but_preserves_known_words_and_ambiguity() {
    let model = LanguageModel::from_corpus("hello world\nhello again\na cat\na car");
    assert_eq!(correction(&model, "hlelo", &[]), Some("hello"));
    assert_eq!(correction(&model, "helo", &[]), Some("hello"));
    assert_eq!(correction(&model, "world", &[]), None);
    assert_eq!(correction(&model, "cap", &[]), None);
    assert_eq!(correction(&model, "@helo", &[]), None);
    assert_eq!(correction(&model, "he", &[]), None);
}

#[test]
fn learned_dictionary_word_breaks_a_tie_without_rewriting_known_words() {
    let model = LanguageModel::from_corpus("a cat\na car");
    assert_eq!(correction(&model, "cap", &["car"]), Some("car"));
    assert_eq!(correction(&model, "cap", &["car", "cat"]), None);
    assert_eq!(correction(&model, "cat", &["car"]), None);
}
