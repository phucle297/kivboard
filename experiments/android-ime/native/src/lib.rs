use jni::JNIEnv;
use jni::objects::JObject;
use jni::sys::{jint, jstring};

// SAFETY: This symbol matches the private native method on ProbeIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_m00_ProbeIme_sample(
    env: JNIEnv<'_>,
    _service: JObject<'_>,
    stage: jint,
) -> jstring {
    let sample = match stage {
        0 => "Tie\u{0302}\u{0301}ng",
        1 => "Tiếng Việt 🚀",
        _ => return std::ptr::null_mut(),
    };
    env.new_string(sample)
        .map_or_else(|_| std::ptr::null_mut(), |value| value.into_raw())
}
