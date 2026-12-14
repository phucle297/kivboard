use jni::JNIEnv;
use jni::objects::{JObject, JString};
use jni::sys::jstring;
use kivboard_core::{EditAction, KeyEvent, handle_key};

// SAFETY: This symbol matches the private native method on ProbeIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_m00_ProbeIme_edit(
    mut env: JNIEnv<'_>,
    _service: JObject<'_>,
    composing: JString<'_>,
    insert: JString<'_>,
) -> jstring {
    let Ok(composing) = env.get_string(&composing).map(String::from) else {
        return std::ptr::null_mut();
    };
    let inserted;
    let event = if insert.is_null() {
        KeyEvent::Commit
    } else {
        let Ok(text) = env.get_string(&insert).map(String::from) else {
            return std::ptr::null_mut();
        };
        inserted = text;
        KeyEvent::InsertText(&inserted)
    };
    // The debug bridge prefixes the replacement with its action tag.
    let edit = match handle_key(&composing, event) {
        Some(EditAction::SetComposition(text)) => format!("S{text}"),
        Some(EditAction::CommitComposition(text)) => format!("C{text}"),
        None => return std::ptr::null_mut(),
    };
    env.new_string(edit)
        .map_or_else(|_| std::ptr::null_mut(), |value| value.into_raw())
}
