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
        ("duawf", "dừa"),
        ("dduawf", "đừa"),
        ("huasw", "hứa"),
        ("quawts", "quắt"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn standalone_w_types_horned_u_and_can_be_escaped() {
    for (keys, expected) in [
        ("w", "ư"),
        ("W", "Ư"),
        ("ww", "w"),
        ("Ww", "W"),
        ("twf", "từ"),
        ("ws", "ứ"),
        ("aw", "ă"),
        ("ow", "ơ"),
        ("uw", "ư"),
        ("uow", "ươ"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn leading_double_w_escapes_the_rest_of_this_word() {
    for (keys, expected) in [
        ("w", "ư"),
        ("ww", "w"),
        ("wwa", "wa"),
        ("wwas", "was"),
        ("wwow", "wow"),
        ("wwuWas", "wuWas"),
        ("WwINDOWS", "WINDOWS"),
        ("www", "ww"),
        ("wwww", "www"),
        ("wwtieengs", "wtieengs"),
        ("wwasfrxjzeewdd", "wasfrxjzeewdd"),
        ("ws", "ứ"),
        ("tieengs", "tiếng"),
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
        ("duaww", "duaw"),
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

#[test]
fn vni_uses_numeric_modifiers_without_triggering_telex_letters() {
    for (keys, expected) in [
        ("tie61ng", "tiếng"),
        ("Vie65t", "Việt"),
        ("D9u7o7ng2", "Đường"),
        ("duong972", "đường"),
        ("a81", "ắ"),
        ("a614", "ẫ"),
        ("a63", "ẩ"),
        ("a630", "â"),
        ("test", "test"),
        ("123", "123"),
    ] {
        let mut word = String::new();
        for key in keys.chars() {
            let Some(EditAction::SetComposition(next)) =
                kivboard_core::telex::handle_vni(&word, KeyEvent::InsertText(&key.to_string()))
            else {
                panic!()
            };
            word = next;
        }
        assert_eq!(word, expected, "{keys}");
    }
}
