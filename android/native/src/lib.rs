use jni::JNIEnv;
use jni::objects::{JByteArray, JFloatArray, JIntArray, JObject, JString};
use jni::sys::{JNI_TRUE, jboolean, jfloat, jint, jintArray, jstring};
use kivboard_core::adaptive_hitbox::{PROFILE_LEN, Profile};
use kivboard_core::correction::correction;
use kivboard_core::glide::decode_glide;
use kivboard_core::language::LanguageModel;
use kivboard_core::layout::{KeyBounds, Layout};
use kivboard_core::telex::{handle_telex, handle_vni, unlikely_vietnamese};
use kivboard_core::touch::Point;
use kivboard_core::{EditAction, KeyEvent, handle_key};
use std::sync::{LazyLock, OnceLock};

static EN_COUNTS: &str = include_str!("../../../core/data/en.counts");
static ENGLISH: LazyLock<LanguageModel> =
    LazyLock::new(|| LanguageModel::from_corpus(include_str!("../../../core/data/en.txt")));
static VIETNAMESE: OnceLock<LanguageModel> = OnceLock::new();
static LARGE_EN: OnceLock<LanguageModel> = OnceLock::new();
static LARGE_VI: OnceLock<LanguageModel> = OnceLock::new();

fn dictionary(telex: jboolean) -> Option<&'static LanguageModel> {
    if telex == JNI_TRUE {
        LARGE_VI.get().or_else(|| VIETNAMESE.get())
    } else {
        Some(LARGE_EN.get().unwrap_or_else(|| &*ENGLISH))
    }
}

// SAFETY: Called from the IME's background dictionary loader.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_expandDictionary(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    corpus: JString<'_>,
    counts: JString<'_>,
    weights: JByteArray<'_>,
) {
    if corpus.is_null() {
        LARGE_EN.get_or_init(|| {
            LanguageModel::with_counts(include_str!("../../../core/data/en.txt"), EN_COUNTS)
                .with_tiny(include_bytes!("../../../core/data/en.kvt"))
        });
    } else if !counts.is_null() {
        LARGE_VI.get_or_init(|| {
            let seed = env
                .get_string(&corpus)
                .map(String::from)
                .unwrap_or_default();
            let data = env
                .get_string(&counts)
                .map(String::from)
                .unwrap_or_default();
            let model = LanguageModel::with_counts(&seed, &data);
            if !weights.is_null()
                && let Ok(bytes) = env.convert_byte_array(&weights)
            {
                model.with_tiny(&bytes)
            } else {
                model
            }
        });
    }
}

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_loadVietnamese(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    corpus: JString<'_>,
) {
    if let Ok(corpus) = env.get_string(&corpus).map(String::from) {
        VIETNAMESE.get_or_init(|| LanguageModel::from_corpus(&corpus));
    }
}

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_edit(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    composing: JString<'_>,
    key: jint,
    mode: jint,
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
    let edit = match mode {
        1 => handle_telex(&composing, event),
        2 => handle_vni(&composing, event),
        // In bilingual mode the IME passes the full literal key history.
        3 => Some(EditAction::SetComposition(bilingual_telex(&composing))),
        _ => handle_key(&composing, event),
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

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_complete(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    typed: JString<'_>,
    telex: jboolean,
    predict: jboolean,
    previous_predictions: JString<'_>,
) -> jstring {
    (|| {
        let typed = String::from(env.get_string(&typed).ok()?);
        let model = dictionary(telex)?;
        let words = if predict == JNI_TRUE {
            model.predict(&typed).join(" ")
        } else {
            let cached = String::from(env.get_string(&previous_predictions).ok()?);
            let likely: Vec<_> = cached.split_whitespace().take(3).collect();
            model.complete_using(&typed, &likely).join(" ")
        };
        Some(env.new_string(words).ok()?.into_raw())
    })()
    .unwrap_or(std::ptr::null_mut())
}

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_correct(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    typed: JString<'_>,
    telex: jboolean,
    learned: JString<'_>,
    replace: jboolean,
) -> jstring {
    (|| {
        let typed = env.get_string(&typed).ok().map(String::from)?;
        let model = dictionary(telex)?;
        let word = if model.frequency(&typed) > 0 {
            &typed
        } else if replace == JNI_TRUE {
            let learned = env.get_string(&learned).ok().map(String::from)?;
            let learned: Vec<_> = learned.split_whitespace().collect();
            return Some(
                env.new_string(correction(model, &typed, &learned)?)
                    .ok()?
                    .into_raw(),
            );
        } else {
            return None;
        };
        Some(env.new_string(word).ok()?.into_raw())
    })()
    .unwrap_or(std::ptr::null_mut())
}

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_decodeGlide(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    visits: JString<'_>,
) -> jstring {
    (|| {
        let visits = env.get_string(&visits).ok().map(String::from)?;
        let word = decode_glide(dictionary(0)?, &visits)?;
        Some(env.new_string(word).ok()?.into_raw())
    })()
    .unwrap_or(std::ptr::null_mut())
}

fn read_bounds(env: &JNIEnv<'_>, bounds: &JIntArray<'_>) -> Option<Vec<KeyBounds>> {
    let mut cells = vec![0; env.get_array_length(bounds).ok()? as usize];
    env.get_int_array_region(bounds, 0, &mut cells).ok()?;
    Some(
        cells
            .chunks_exact(4)
            .map(|cell| KeyBounds {
                row: 0,
                column: 0,
                left: cell[0] as u32,
                top: cell[1] as u32,
                right: cell[2] as u32,
                bottom: cell[3] as u32,
            })
            .collect(),
    )
}

// SAFETY: This symbol matches the native method on KeyboardView.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KeyboardView_adaptTap(
    env: JNIEnv<'_>,
    _view: JObject<'_>,
    bounds: JIntArray<'_>,
    index: jint,
    x: jfloat,
    y: jfloat,
    state: JFloatArray<'_>,
    learn: jboolean,
) -> jint {
    (|| {
        let keys = read_bounds(&env, &bounds)?;
        keys.get(index as usize)?;
        if env.get_array_length(&state).ok()? as usize != PROFILE_LEN {
            return None;
        }
        let mut profile = Profile::default();
        env.get_float_array_region(&state, 0, &mut profile.0).ok()?;
        let point = Point { x, y };
        if learn == JNI_TRUE {
            profile.observe(&keys, index as usize, point);
            env.set_float_array_region(&state, 0, &profile.0).ok()?;
            Some(index)
        } else {
            Some(profile.select(&keys, index as usize, point) as jint)
        }
    })()
    .unwrap_or(index)
}

// English unigrams precede the n-grams in the bundled counts. Borrow their
// spellings so bilingual typing need not initialize the entire English model.
fn english_literal(input: &str) -> bool {
    static WORDS: LazyLock<Vec<&str>> = LazyLock::new(|| {
        EN_COUNTS
            .lines()
            .filter_map(|line| line.split_once('\t').map(|(word, _)| word))
            .take_while(|word| !word.contains(' '))
            .collect()
    });
    WORDS
        .binary_search(&input.to_ascii_lowercase().as_str())
        .is_ok()
}

// A direct modifier on a Vietnamese vowel wins even if the resulting
// syllable is missing from the dictionary. Keep the same priority when
// the modifier is repeated to escape it (his → hí, hiss → his).
fn explicit_telex(keys: &str) -> bool {
    let lower = keys.to_ascii_lowercase();
    let vowels = ['a', 'e', 'i', 'o', 'u', 'y'];
    let Some(first_vowel) = lower.find(vowels) else {
        return false;
    };
    // In "gi" and "qu" the second letter joins the onset before a vowel.
    let (onset, rhyme) =
        if (lower.starts_with("gi") || lower.starts_with("qu")) && lower[2..].starts_with(vowels) {
            lower.split_at(2)
        } else {
            lower.split_at(first_vowel)
        };
    const ONSETS: &[&str] = &[
        "", "b", "c", "ch", "d", "dd", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh",
        "nh", "p", "ph", "qu", "r", "s", "t", "th", "tr", "v", "x",
    ];
    if !ONSETS.contains(&onset) {
        return false;
    }
    let [vowel, modifier, rest @ ..] = rhyme.as_bytes() else {
        return false;
    };
    let tone = |key: &u8| b"sfrxj".contains(key);
    let shape = matches!((vowel, modifier), (b'a' | b'o' | b'u', b'w'))
        || vowel == modifier && b"aeo".contains(vowel);
    (shape || tone(modifier))
        && (rest.is_empty() || rest == [*modifier] || shape && matches!(rest, [key] if tone(key)))
}

fn bilingual_telex(keys: &str) -> String {
    let mut word = String::new();
    for key in keys.chars() {
        let mut utf8 = [0; 4];
        if let Some(EditAction::SetComposition(next)) =
            handle_telex(&word, KeyEvent::InsertText(key.encode_utf8(&mut utf8)))
        {
            word = next;
        }
    }
    // The initial ww has already collapsed to w. A dictionary hit such
    // as "www" must not restore the consumed escape.
    if !word.starts_with(['w', 'W'])
        && keys.len() >= 3
        && keys != word
        && (english_literal(keys) || unlikely_vietnamese(&word))
        && !explicit_telex(keys)
        && dictionary(JNI_TRUE).is_none_or(|model| model.frequency(&word.to_lowercase()) == 0)
    {
        keys.to_owned()
    } else {
        word
    }
}

// SAFETY: This symbol matches the native method on KivBoardIme.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_kivboard_android_KivBoardIme_englishLiteral(
    mut env: JNIEnv<'_>,
    _ime: JObject<'_>,
    input: JString<'_>,
) -> jboolean {
    env.get_string(&input)
        .is_ok_and(|value| english_literal(&String::from(value))) as jboolean
}

#[cfg(test)]
mod tests {
    #[test]
    fn literal_english_words_exclude_telex_sequences_and_phrases() {
        for word in ["Test", "HELLO", "world", "online"] {
            assert!(super::english_literal(word));
        }
        for keys in ["tieengs", "vieetj", "do that"] {
            assert!(!super::english_literal(keys));
        }
    }

    #[test]
    fn bilingual_composition_recovers_unlisted_words_while_typing() {
        for keys in [
            "wuwa", "wuw", "WuWa", "WUWA", "Wukong", "kivboard", "webapp",
        ] {
            assert!(!super::english_literal(keys), "{keys}");
            assert_eq!(super::bilingual_telex(keys), keys);
        }
    }

    #[test]
    fn double_w_takes_priority_over_english_detection_and_vietnamese_modifiers() {
        for (keys, expected) in [
            ("w", "ư"),
            ("ww", "w"),
            ("wwas", "was"),
            ("wwees", "wees"),
            ("wwow", "wow"),
            ("WwOrld", "WOrld"),
            ("www", "ww"),
            ("wwww", "www"),
            ("wwindows", "windows"),
            ("wwuwas", "wuwas"),
            ("wuwa", "wuwa"),
            ("howw", "how"),
            ("his", "hí"),
        ] {
            assert_eq!(super::bilingual_telex(keys), expected, "{keys}");
        }
    }

    #[test]
    fn bilingual_telex_prioritizes_modifiers_and_their_escapes() {
        for (keys, expected) in [
            ("hi", "hi"),
            ("his", "hí"),
            ("hiss", "his"),
            ("His", "Hí"),
            ("Hiss", "His"),
            ("HIS", "HÍ"),
            ("HISS", "HIS"),
            ("the", "the"),
            ("thee", "thê"),
            ("theee", "thee"),
            ("Thee", "Thê"),
            ("thees", "thế"),
            ("her", "hẻ"),
            ("herr", "her"),
            ("see", "sê"),
            ("seee", "see"),
            ("seeking", "seeking"),
            ("history", "history"),
        ] {
            assert_eq!(super::bilingual_telex(keys), expected, "{keys}");
        }
    }

    #[test]
    fn bilingual_telex_shows_the_horn_before_a_tone_or_escape() {
        for (keys, expected) in [
            ("h", "h"),
            ("ho", "ho"),
            ("how", "hơ"),
            ("howr", "hở"),
            ("howw", "how"),
            ("How", "Hơ"),
            ("Howr", "Hở"),
            ("Howw", "How"),
            ("HOW", "HƠ"),
            ("HOWW", "HOW"),
            ("cow", "cơ"),
            ("coww", "cow"),
            ("show", "show"),
            ("know", "know"),
            ("window", "window"),
            ("however", "however"),
            ("wuwa", "wuwa"),
        ] {
            assert_eq!(super::bilingual_telex(keys), expected, "{keys}");
        }
    }

    #[test]
    fn bilingual_composition_preserves_recognized_english_and_telex() {
        super::LARGE_VI.get_or_init(|| {
            super::LanguageModel::with_counts(
                include_str!("../../../core/data/vi.txt"),
                include_str!("../../../core/data/vi.counts"),
            )
        });
        for (keys, expected) in [
            ("Test", "Test"),
            ("ios", "ios"),
            ("iOS", "iOS"),
            ("vnexpress", "vnexpress"),
            ("VnExpress", "VnExpress"),
            ("gios", "gió"),
            ("nghieeng", "nghiêng"),
            ("thuowng", "thương"),
            ("nguwowif", "người"),
            ("was", "was"),
            ("his", "hí"),
            ("hiss", "his"),
            ("thee", "thê"),
            ("theee", "thee"),
            ("history", "history"),
            ("class", "class"),
            ("dof", "dò"),
            ("how", "hơ"),
            ("w", "ư"),
            ("ww", "w"),
            ("wu", "ưu"),
            ("wa", "ưa"),
            ("ws", "ứ"),
            ("uw", "ư"),
            ("uow", "ươ"),
            ("twf", "từ"),
            ("Xiusuu", "Xíuuu"),
            ("truowngf", "trường"),
            ("quawts", "quắt"),
            ("gias", "giá"),
            ("bans", "bán"),
            ("duawf", "dừa"),
            ("tieengs", "tiếng"),
        ] {
            assert_eq!(super::bilingual_telex(keys), expected);
        }
    }
}
