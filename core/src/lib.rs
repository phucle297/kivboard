//! Platform-independent keyboard logic for KivBoard.
//!
//! Android and iOS own their system keyboard integration and rendering.

#![forbid(unsafe_code)]

pub mod adaptive_hitbox;
pub mod correction;
pub mod glide;
pub mod language;
pub mod layout;
pub mod next_letter;
pub mod telex;
pub mod tiny;
pub mod touch;

/// The meaning of a key after the platform maps it from a layout.
#[derive(Debug, PartialEq, Eq)]
pub enum KeyEvent<'a> {
    InsertText(&'a str),
    Backspace,
    Commit,
}

/// An edit that applies only to the keyboard's current composition.
#[derive(Debug, PartialEq, Eq)]
pub enum EditAction {
    SetComposition(String),
    CommitComposition(String),
}

/// Applies a key to the composition owned by the caller, without retaining state
/// or inspecting the editor. An empty `composing` means there is no composition.
/// The caller updates its copy only after the editor accepts the returned edit.
#[must_use]
pub fn handle_key(composing: &str, event: KeyEvent<'_>) -> Option<EditAction> {
    match event {
        KeyEvent::InsertText(text) if !text.is_empty() => {
            let mut next = composing.to_owned();
            next.push_str(text);
            Some(EditAction::SetComposition(next))
        }
        KeyEvent::Backspace if !composing.is_empty() => {
            let mut next = composing.to_owned();
            next.pop();
            Some(EditAction::SetComposition(next))
        }
        KeyEvent::Commit if !composing.is_empty() => {
            Some(EditAction::CommitComposition(composing.to_owned()))
        }
        _ => None,
    }
}
