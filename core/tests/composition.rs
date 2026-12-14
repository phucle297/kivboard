use kivboard_core::{EditAction, KeyEvent, handle_key};

#[test]
fn appends_unicode_verbatim_and_commits_the_entire_composition() {
    let prefix = "Tie\u{0302}\u{0301}ng";
    assert_eq!(
        handle_key("", KeyEvent::InsertText(prefix)),
        Some(EditAction::SetComposition(prefix.into())),
    );
    let Some(EditAction::SetComposition(next)) =
        handle_key(prefix, KeyEvent::InsertText(" Việt 🚀"))
    else {
        panic!("insert must replace the composition");
    };
    let expected = "Tie\u{0302}\u{0301}ng Việt 🚀";
    assert_eq!(next, expected);
    assert_eq!(
        handle_key(&next, KeyEvent::Commit),
        Some(EditAction::CommitComposition(expected.into())),
    );
}

#[test]
fn empty_insert_and_commit_without_composition_are_noops() {
    assert_eq!(handle_key("đang soạn", KeyEvent::InsertText("")), None);
    assert_eq!(handle_key("", KeyEvent::Commit), None);
}

#[test]
fn backspace_removes_one_unicode_scalar_from_the_active_composition() {
    assert_eq!(handle_key("", KeyEvent::Backspace), None);
    assert_eq!(
        handle_key("á🚀", KeyEvent::Backspace),
        Some(EditAction::SetComposition("á".into())),
    );
    assert_eq!(
        handle_key("á", KeyEvent::Backspace),
        Some(EditAction::SetComposition(String::new())),
    );
}
