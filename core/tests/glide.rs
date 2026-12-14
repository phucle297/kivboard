use kivboard_core::{glide::decode_glide, language::LanguageModel};

#[test]
fn matches_ordered_centers_and_double_letters_without_guessing_on_ties() {
    let model = LanguageModel::from_corpus("hello hello help\nword world\nfeel fell");
    assert_eq!(decode_glide(&model, "heilo"), Some("hello"));
    assert_eq!(decode_glide(&model, "world"), Some("world"));
    assert_eq!(decode_glide(&model, "hleo"), None);
    assert_eq!(decode_glide(&model, "fel"), None);
    assert_eq!(decode_glide(&model, "he"), None);
}
