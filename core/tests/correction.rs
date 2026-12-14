use kivboard_core::{correction::correction, language::LanguageModel};

#[test]
fn fixes_a_transposition_but_preserves_known_words_and_ambiguity() {
    let model = LanguageModel::from_corpus("hello world\nhello again\na cat\na car");
    assert_eq!(correction(&model, "hlelo", None), Some("hello"));
    assert_eq!(correction(&model, "helo", None), Some("hello"));
    assert_eq!(correction(&model, "world", None), None);
    assert_eq!(correction(&model, "cap", None), None);
    assert_eq!(correction(&model, "@helo", None), None);
    assert_eq!(correction(&model, "he", None), None);
}
