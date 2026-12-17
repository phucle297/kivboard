use kivboard_core::telex::handle_telex;
use kivboard_core::{EditAction, KeyEvent};

fn type_keys(keys: &str) -> String {
    keys.chars().fold(String::new(), |word, key| {
        let mut utf8 = [0; 4];
        let Some(EditAction::SetComposition(next)) =
            handle_telex(&word, KeyEvent::InsertText(key.encode_utf8(&mut utf8)))
        else {
            panic!("typing must replace the composition");
        };
        next
    })
}

#[test]
fn enters_all_tones_and_vietnamese_letter_shapes() {
    for (keys, expected) in [
        ("ma", "ma"),
        ("mas", "má"),
        ("Xiusuu", "Xíuuu"),
        ("Xiuuus", "Xíuuu"),
        ("Xisuuu", "Xíuuu"),
        ("maifi", "màii"),
        ("maf", "mà"),
        ("mar", "mả"),
        ("max", "mã"),
        ("maj", "mạ"),
        ("ddawng", "đăng"),
        ("caans", "cấn"),
        ("tieengs", "tiếng"),
        ("vieetj", "việt"),
        ("ddoongf", "đồng"),
        ("moir", "mỏi"),
        ("mowis", "mới"),
        ("tuwf", "từ"),
        ("truowngf", "trường"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn shift_preserves_case_when_telex_changes_letters() {
    for (keys, expected) in [
        ("Ddawng", "Đăng"),
        ("Asnh", "Ánh"),
        ("TieengS", "Tiếng"),
        ("VIEETJ", "VIỆT"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn places_tones_independent_of_when_the_tone_key_arrives() {
    for (keys, expected) in [
        ("tieesng", "tiếng"),
        ("asnh", "ánh"),
        ("tusa", "túa"),
        ("tuasn", "tuán"),
        ("qusa", "quá"),
        ("quar", "quả"),
        ("gif", "gì"),
        ("gias", "giá"),
        ("hoaf", "hoà"),
        ("thuyeenf", "thuyền"),
        ("truofwng", "trường"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn replaces_or_removes_marks_and_escapes_literal_keys() {
    for (keys, expected) in [
        ("mass", "mas"),
        ("masr", "mả"),
        ("aaaz", "aaz"),
        ("awww", "aww"),
        ("ddd", "dd"),
        ("ddaaufz", "dau"),
        ("truoww", "truow"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn edits_and_commits_decomposed_vietnamese_as_nfc() {
    let text = "vie\u{0302}\u{0323}t";
    assert_eq!(
        handle_telex(text, KeyEvent::Backspace),
        Some(EditAction::SetComposition("việ".into())),
    );
    assert_eq!(
        handle_telex(text, KeyEvent::Commit),
        Some(EditAction::CommitComposition("việt".into())),
    );
    assert_eq!(
        handle_telex("tie\u{0302}ng", KeyEvent::InsertText("s")),
        Some(EditAction::SetComposition("tiếng".into())),
    );
}
