use std::ffi::{CStr, c_char};

use crate::models::Message;
use crate::state::headless::ReadStateStore;

#[no_mangle]
pub extern "C" fn lampcord_core_ping() -> i32 {
    42
}

/// Parses a JSON message payload. Returns message id as u64, or 0 on error.
#[no_mangle]
pub unsafe extern "C" fn lampcord_core_parse_message_id(json_ptr: *const c_char) -> u64 {
    if json_ptr.is_null() {
        return 0;
    }
    let Ok(s) = CStr::from_ptr(json_ptr).to_str() else {
        return 0;
    };
    match serde_json::from_str::<Message>(s) {
        Ok(m) => m.id.get(),
        Err(_) => 0,
    }
}

/// Parses `count` JSON messages concatenated as a JSON array. Returns number successfully parsed.
#[no_mangle]
pub unsafe extern "C" fn lampcord_core_parse_messages_batch(json_ptr: *const c_char) -> u32 {
    if json_ptr.is_null() {
        return 0;
    }
    let Ok(s) = CStr::from_ptr(json_ptr).to_str() else {
        return 0;
    };
    match serde_json::from_str::<Vec<Message>>(s) {
        Ok(v) => v.len() as u32,
        Err(_) => 0,
    }
}

/// Compute unread channel count and total mentions from flat arrays.
/// `channel_ids`, `last_ids`, `ack_ids`, `mention_counts` have length `n`.
/// Returns (unread_count << 32) | total_mentions as u64.
#[no_mangle]
pub unsafe extern "C" fn lampcord_core_compute_unread(
    channel_ids: *const u64,
    last_ids: *const u64,
    ack_ids: *const u64,
    mention_counts: *const u32,
    n: usize,
) -> u64 {
    if channel_ids.is_null() || last_ids.is_null() || ack_ids.is_null() || mention_counts.is_null() {
        return 0;
    }
    let channel_ids = std::slice::from_raw_parts(channel_ids, n);
    let last_ids = std::slice::from_raw_parts(last_ids, n);
    let ack_ids = std::slice::from_raw_parts(ack_ids, n);
    let mention_counts = std::slice::from_raw_parts(mention_counts, n);
    let mut store = ReadStateStore::new();
    for i in 0..n {
        store.upsert(channel_ids[i], last_ids[i], ack_ids[i], mention_counts[i]);
    }
    let unread = store.unread_count() as u64;
    let mentions = store.total_mentions() as u64;
    (unread << 32) | mentions
}

/// Like compute_unread but takes JSON array of objects:
/// [{"c":u64,"l":u64,"a":u64,"m":u32}, ...]
/// Returns (unread_count << 32) | total_mentions as u64.
#[no_mangle]
pub unsafe extern "C" fn lampcord_core_compute_unread_json(json_ptr: *const c_char) -> u64 {
    if json_ptr.is_null() {
        return 0;
    }
    let Ok(s) = CStr::from_ptr(json_ptr).to_str() else {
        return 0;
    };
    #[derive(serde::Deserialize)]
    struct Row { c: u64, l: u64, a: u64, m: u32 }
    let rows: Vec<Row> = match serde_json::from_str(s) {
        Ok(v) => v,
        Err(_) => return 0,
    };
    let mut store = ReadStateStore::new();
    for r in &rows {
        store.upsert(r.c, r.l, r.a, r.m);
    }
    let unread = store.unread_count() as u64;
    let mentions = store.total_mentions() as u64;
    (unread << 32) | mentions
}

#[cfg(feature = "jni")]
pub mod jni_exports {
    use super::*;
    use jni::JNIEnv;
    use jni::objects::{JClass, JString};
    use jni::sys::{jint, jlong, jstring};

    #[no_mangle]
    pub extern "system" fn Java_me_lampu_lampcord_core_NativeCore_ping(
        _env: JNIEnv,
        _class: JClass,
    ) -> jint {
        lampcord_core_ping()
    }

    #[no_mangle]
    pub unsafe extern "system" fn Java_me_lampu_lampcord_core_NativeCore_parseMessageId<'local>(
        mut env: JNIEnv<'local>,
        _class: JClass<'local>,
        json: JString<'local>,
    ) -> jlong {
        let s: String = env.get_string(&json).map(|v| v.into()).unwrap_or_default();
        match serde_json::from_str::<Message>(&s) {
            Ok(m) => m.id.get() as i64,
            Err(_) => 0,
        }
    }

    #[no_mangle]
    pub unsafe extern "system" fn Java_me_lampu_lampcord_core_NativeCore_parseMessagesBatch<'local>(
        mut env: JNIEnv<'local>,
        _class: JClass<'local>,
        json: JString<'local>,
    ) -> jint {
        let s: String = env.get_string(&json).map(|v| v.into()).unwrap_or_default();
        match serde_json::from_str::<Vec<Message>>(&s) {
            Ok(v) => v.len() as i32,
            Err(_) => 0,
        }
    }

    #[no_mangle]
    pub unsafe extern "system" fn Java_me_lampu_lampcord_core_NativeCore_computeUnreadJson<'local>(
        mut env: JNIEnv<'local>,
        _class: JClass<'local>,
        json: JString<'local>,
    ) -> jlong {
        let s: String = env.get_string(&json).map(|v| v.into()).unwrap_or_default();
        let c = std::ffi::CString::new(s).unwrap_or_default();
        lampcord_core_compute_unread_json(c.as_ptr()) as i64
    }
}
