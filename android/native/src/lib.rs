use jni::JNIEnv;
use jni::objects::{JIntArray, JObject, JString};
use jni::sys::{JNI_TRUE, jboolean, jint, jintArray, jstring};
use kivboard_core::layout::Layout;
use kivboard_core::telex::handle_telex;
use kivboard_core::{EditAction, KeyEvent, handle_key};

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_edit(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    composing: JString<'_>,
    key: jint,
    telex: jboolean,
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
    let edit = if telex == JNI_TRUE {
        handle_telex(&composing, event)
    } else {
        handle_key(&composing, event)
    };
    let result = match edit {
        Some(EditAction::SetComposition(text) | EditAction::CommitComposition(text)) => text,
        None => return std::ptr::null_mut(),
    };
    env.new_string(result)
        .map_or_else(|_| std::ptr::null_mut(), |value| value.into_raw())
}

// SAFETY: This symbol matches the native method on KeyboardView.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KeyboardView_fit(
    env: JNIEnv<'_>,
    _view: JObject<'_>,
    weights: JIntArray<'_>,
    width: jint,
    height: jint,
) -> jintArray {
    let result = (|| {
        let mut weights_buffer = vec![0; env.get_array_length(&weights).ok()? as usize];
        env.get_int_array_region(&weights, 0, &mut weights_buffer)
            .ok()?;
        let weights: Vec<_> = weights_buffer
            .into_iter()
            .map(|weight| weight as u32)
            .collect();
        let rows: Vec<_> = weights.split(|&weight| weight == 0).collect();
        let layout = Layout::fit(&rows, width.try_into().ok()?, height.try_into().ok()?)?;
        let bounds: Vec<_> = layout
            .keys()
            .iter()
            .flat_map(|key| {
                [
                    key.left as jint,
                    key.top as jint,
                    key.right as jint,
                    key.bottom as jint,
                ]
            })
            .collect();
        let array = env.new_int_array(bounds.len() as jint).ok()?;
        env.set_int_array_region(&array, 0, &bounds).ok()?;
        Some(array.into_raw())
    })();
    result.unwrap_or(std::ptr::null_mut())
}
