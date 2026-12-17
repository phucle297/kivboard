use kivboard_core::language::{Language, LanguageModel, starter_model};

#[test]
fn normalizes_tokens_and_does_not_train_pairs_across_sentences() {
    let model = LanguageModel::from_corpus("Ăn cơm. Cơm nóng\nĂn cháo");
    assert_eq!(
        model.words().collect::<Vec<_>>(),
        ["cháo", "cơm", "nóng", "ăn"]
    );
    assert_eq!(model.frequency("ăn"), 2);
    assert!(model.score(Some("ăn"), "cơm") > model.score(None, "cơm"));
    assert_eq!(model.score(Some("cơm"), "cơm"), model.score(None, "cơm"));
    assert_eq!(model.score(Some("ăn"), "missing"), 0);
}

#[test]
fn starter_models_keep_languages_separate() {
    let vi = starter_model(Language::Vietnamese);
    let en = starter_model(Language::English);
    assert!(vi.frequency("tiếng") > 0 && en.frequency("hello") > 0);
    assert_eq!(vi.frequency("hello"), 0);
    assert_eq!(en.frequency("tiếng"), 0);
    assert!(en.score(Some("good"), "morning") > en.score(Some("good"), "today"));
}

#[test]
fn completes_prefixes_with_case_accents_and_stable_ranking() {
    let model = kivboard_core::language::LanguageModel::from_corpus("tiếng tiếng tiền tìm đi học hello help");
    assert_eq!(model.completions("Tie"), ["Tiếng", "Tiền"]);
    assert_eq!(model.completions("TI"), ["TIẾNG", "TIỀN"]);
    assert_eq!(model.completions("d"), ["đi"]);
    assert_eq!(model.completions("hel"), ["hello", "help"]);
    assert!(model.completions("tiếng").is_empty());
    assert!(model.completions("").is_empty());
}

#[test]
fn predicts_specific_context_then_backs_off_without_crossing_sentences() {
    let model = LanguageModel::from_corpus("đi học bài. đi học bài. tự học thêm. học nghề");
    assert_eq!(model.predict("TỰ HỌC"), ["thêm", "bài", "nghề"]);
    assert_eq!(model.predict("đang học")[0], "bài");
    assert!(model.predict("bài").is_empty());
    assert!(model.predict("").is_empty());
    assert!(model.predict("nghề").is_empty());
}

#[test]
fn predicts_common_vietnamese_phrases() {
    let vi = starter_model(Language::Vietnamese);
    assert!(vi.words().count() > 1000);
    for (context, expected) in [
        ("xin", "chào"), ("cảm", "ơn"), ("tiếng", "việt"),
        ("bàn", "phím"), ("chúc mừng", "sinh"), ("đơn", "hàng"),
        ("điện", "thoại"), ("thành phố", "hồ"), ("giao hàng", "miễn"),
    ] {
        assert!(vi.predict(context).contains(&expected), "{context}");
    }
}
