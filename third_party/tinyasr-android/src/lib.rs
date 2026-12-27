//! JNI bridge for tinyasr. Exposes a tiny handle-based API to `TinyAsrNative` in Kotlin.
#![allow(unsafe_code)]

use std::path::Path;

use jni::objects::{JClass, JFloatArray, JObject, JString};
use jni::sys::{jfloat, jint, jlong, jstring};
use jni::JNIEnv;
use tinyasr::Models;

fn read_string(env: &mut JNIEnv, s: &JString) -> Result<String, String> {
    env.get_string(s)
        .map(|v| v.into())
        .map_err(|e| format!("bad string argument: {e}"))
}

#[no_mangle]
pub extern "system" fn Java_pro_opencode_mobile_data_TinyAsrNative_nativeVersion(
    _env: JNIEnv,
    _class: JClass,
) -> jint {
    tinyasr::version() as jint
}

fn load_impl(
    env: &mut JNIEnv,
    asr: &JString,
    vad: &JString,
    para: &JString,
    threads: jint,
) -> Result<jlong, String> {
    let asr_path = read_string(env, asr)?;
    let vad_path = read_string(env, vad)?;
    let para_path = read_string(env, para)?;
    if asr_path.is_empty() || vad_path.is_empty() {
        return Err("no model paths".to_string());
    }
    let mut models = Models::load_file(&asr_path, &vad_path).map_err(|e| e.to_string())?;
    if !para_path.is_empty() {
        models
            .set_para_file(Some(Path::new(&para_path)))
            .map_err(|e| e.to_string())?;
    }
    models.set_threads(threads.max(1) as usize);
    Ok(Box::into_raw(Box::new(models)) as jlong)
}

#[no_mangle]
pub extern "system" fn Java_pro_opencode_mobile_data_TinyAsrNative_nativeLoad(
    mut env: JNIEnv,
    _class: JClass,
    asr: JString,
    vad: JString,
    para: JString,
    threads: jint,
) -> jlong {
    match load_impl(&mut env, &asr, &vad, &para, threads) {
        Ok(p) => p,
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", e);
            0
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_pro_opencode_mobile_data_TinyAsrNative_nativeFree(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle != 0 {
        unsafe {
            drop(Box::from_raw(handle as *mut Models));
        }
    }
}

fn append_words(out: &mut String, words: &[tinyasr::Word]) {
    for w in words {
        let t = w.text.as_str();
        if t == "\n" || t == "\n\n" {
            if !out.is_empty() {
                while out.ends_with(' ') {
                    out.pop();
                }
                out.push_str(t);
            }
            continue;
        }
        if !out.is_empty() && !out.ends_with('\n') && !w.join {
            out.push(' ');
        }
        out.push_str(t);
    }
}

fn transcribe_impl(
    env: &mut JNIEnv,
    handle: jlong,
    lang: &JString,
    samples: &JFloatArray,
    beam: jint,
) -> Result<String, String> {
    if handle == 0 {
        return Err("tinyasr model is not loaded".to_string());
    }
    let models = unsafe { &*(handle as *const Models) };
    let lang = read_string(env, lang)?;
    let len = env
        .get_array_length(samples)
        .map_err(|e| format!("audio array: {e}"))? as usize;
    let mut pcm: Vec<f32> = vec![0.0; len];
    if len > 0 {
        env.get_float_array_region(samples, 0, &mut pcm)
            .map_err(|e| format!("audio array: {e}"))?;
    }
    let beam = if beam > 0 { beam as usize } else { tinyasr::DEFAULT_BEAM };
    let mut tr = tinyasr::Transcription::new(models, &lang, beam).map_err(|e| e)?;
    let mut out = String::new();
    for part in pcm.chunks(16_000) {
        tr.push(part);
        while let Some(ws) = tr.next() {
            append_words(&mut out, &ws);
        }
    }
    tr.finish();
    while let Some(ws) = tr.next() {
        append_words(&mut out, &ws);
    }
    Ok(out.trim().to_string())
}

#[no_mangle]
pub extern "system" fn Java_pro_opencode_mobile_data_TinyAsrNative_nativeTranscribe(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    lang: JString,
    samples: JFloatArray,
    beam: jint,
) -> jstring {
    match transcribe_impl(&mut env, handle, &lang, &samples, beam) {
        Ok(text) => match env.new_string(text) {
            Ok(s) => s.into_raw(),
            Err(e) => {
                let _ = env.throw_new("java/lang/RuntimeException", format!("result string: {e}"));
                std::ptr::null_mut()
            }
        },
        Err(e) => {
            let _ = env.throw_new("java/lang/RuntimeException", e);
            std::ptr::null_mut()
        }
    }
}

// Keep the unused import warning away when building without the c-api feature.
const _: Option<JObject> = None;
#[allow(dead_code)]
fn _unused(_: jfloat) {}
