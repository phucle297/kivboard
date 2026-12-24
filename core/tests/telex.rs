use kivboard_core::telex::{handle_telex, telex_word as type_keys};
use kivboard_core::{EditAction, KeyEvent};

#[test]
fn enters_all_tones_and_vietnamese_letter_shapes() {
    for (keys, expected) in [
        ("ma", "ma"),
        ("mas", "má"),
        ("Xiusuu", "Xíuuu"),
        ("Xiuuus", "Xiuuus"),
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
        ("WW", "W"),
        ("Ww", "Uw"),
        ("wsw", "w"),
        ("uww", "uw"),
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
fn double_w_undo_does_not_disable_telex_rules() {
    for (keys, expected) in [
        ("w", "ư"),
        ("ww", "w"),
        ("wwa", "wa"),
        ("wwas", "was"),
        ("wwow", "wow"),
        ("wwees", "wees"),
        ("WwOrld", "UwOrld"),
        ("wwindows", "windows"),
        ("wwuwas", "wuwas"),
        ("wwuWas", "wuWas"),
        ("WwINDOWS", "UwINDOWS"),
        ("www", "ww"),
        ("wwww", "www"),
        ("wwtieengs", "wtieengs"),
        ("wwasfrxjzeewdd", "wasfrxjzeewđ"),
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
        ("Hiss", "His"),
        ("HIS", "HÍ"),
        ("HISS", "HIS"),
        ("How", "Hơ"),
        ("Howr", "Hở"),
        ("Howw", "How"),
        ("HOW", "HƠ"),
        ("HOWW", "HOW"),
        ("Thee", "Thê"),
        ("WuWa", "UuWa"),
        ("WUWA", "UUWA"),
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
        ("qusa", "qusa"),
        ("quas", "quá"),
        ("quar", "quả"),
        ("gif", "gì"),
        ("gias", "giá"),
        ("gios", "gió"),
        ("nghieeng", "nghiêng"),
        ("thuowng", "thương"),
        ("nguwowif", "người"),
        ("dof", "dò"),
        ("bans", "bán"),
        ("hoaf", "hòa"),
        ("thuyr", "thủy"),
        ("gifa", "già"),
        ("gieengs", "giếng"),
        ("gieengf", "giềng"),
        ("thuowngf", "thường"),
        ("nguyeenx", "nguyễn"),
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
        ("ddaaufz", "đâu"),
        ("awz", "ăz"),
        ("awsz", "ă"),
        ("truoww", "truow"),
        ("duaww", "duaw"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

// Reference outputs from x-UniKey 1.0.4, default Telex. Check the visible
// result before Space, including prefixes that could also be English words.
#[test]
fn telex_keeps_transformations_until_the_typist_undoes_them() {
    for (keys, expected) in [
        ("wu", "ưu"),
        ("wuw", "uuw"),
        ("wuwa", "uuwa"),
        ("was", "ứa"),
        ("window", "ưindow"),
        ("Wukong", "Ưukong"),
        ("kivboard", "kivboard"),
        ("webapp", "ưebapp"),
        ("Test", "Tét"),
        ("iOS", "iOS"),
        ("vnexpress", "vnexpress"),
        ("VnExpress", "VnExpress"),
        ("however", "hơever"),
        ("seeking", "sêking"),
        ("show", "show"),
        ("know", "know"),
        ("thees", "thế"),
        ("her", "hẻ"),
        ("herr", "her"),
        ("see", "sê"),
        ("seee", "see"),
        ("cow", "cơ"),
        ("coww", "cow"),
        ("his", "hí"),
        ("His", "Hí"),
        ("hiss", "his"),
        ("hissa", "hisa"),
        ("history", "hítory"),
        ("hisstory", "history"),
        ("how", "hơ"),
        ("howr", "hở"),
        ("howw", "how"),
        ("howwever", "however"),
        ("thee", "thê"),
        ("theee", "thee"),
        ("theees", "thees"),
        ("boooks", "books"),
        ("ios", "ios"),
        ("class", "class"),
        ("gifts", "gìts"),
        ("wish", "ứih"),
        ("wash", "ứah"),
        ("tieengs", "tiếng"),
        ("vieetj", "việt"),
    ] {
        assert_eq!(type_keys(keys), expected, "{keys}");
    }
}

#[test]
fn deleting_a_final_consonant_repositions_the_tone() {
    assert_eq!(
        handle_telex("hoàn", KeyEvent::Backspace),
        Some(EditAction::SetComposition("hòa".into()))
    );
    assert_eq!(
        handle_telex("ư", KeyEvent::InsertText("w")),
        Some(EditAction::SetComposition("w".into()))
    );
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
        ("a11", "a1"),
        ("a111", "a11"),
        ("a66", "a6"),
        ("o77", "o7"),
        ("a88", "a8"),
        ("d99", "d9"),
        ("vie65t5", "viêt5"),
        ("covid19", "covid19"),
        ("file1", "file1"),
        ("iphone17", "iphone17"),
        ("windows11", "windows11"),
        ("test1", "test1"),
        ("hoa2", "hòa"),
        ("hoa2n", "hoàn"),
        ("gi2a", "già"),
        ("thuo7ng2", "thường"),
        ("thuo73", "thuở"),
        ("nguoi72", "người"),
        ("qua6n", "quân"),
        ("mua7", "mưa"),
        ("hoa8c5", "hoặc"),
        ("xoa7", "xoa7"),
        ("khuyu3", "khuỷu"),
        ("NG3", "NG3"),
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

#[test]
fn vni_backspace_and_other_alphabets_keep_the_word() {
    use kivboard_core::telex::handle_vni;
    assert_eq!(
        handle_vni("hoàn", KeyEvent::Backspace),
        Some(EditAction::SetComposition("hòa".into()))
    );
    assert_eq!(
        handle_vni("việt", KeyEvent::Commit),
        Some(EditAction::CommitComposition("việt".into()))
    );
}
