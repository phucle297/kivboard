use jni::JNIEnv;
use jni::objects::{JObject, JString};
use jni::sys::{jint, jstring};
use kivboard_core::{EditAction, KeyEvent, handle_key};

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_edit(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    composing: JString<'_>,
    key: jint,
) -> jstring {
    let Ok(composing) = env.get_string(&composing).map(String::from) else {
        return std::ptr::null_mut();
    };
    let mut utf8 = [0; 4];
    let event = match key {
        -1 => KeyEvent::Commit,
        -2 => KeyEvent::Backspace,
        _ => match char::from_u32(key as u32) {
            Some(c) => KeyEvent::InsertText(c.encode_utf8(&mut utf8)),
            None => return std::ptr::null_mut(),
        },
    };
    let result = match handle_key(&composing, event) {
        Some(EditAction::SetComposition(text) | EditAction::CommitComposition(text)) => text,
        None => return std::ptr::null_mut(),
    };
    env.new_string(result)
        .map_or_else(|_| std::ptr::null_mut(), |value| value.into_raw())
}
