//! جسر JNI صغير فوق واجهة C الأصلية لمشغّل PSD2Live (`p2l_runtime`): تحميل .p2lrt، المعاملات،
//! المقاطع، السلوكيات (رمش/تنفس/نظر)، التحديث، والرسم بالراسم البرمجي الأصلي p2l_render إلى ByteBuffer.
//! ما بيه أي منطق رسم أو تشويه خاص بشخبط: كل شي ينادي دوال المشغل نفسه.
#![allow(non_snake_case)]
// الدوال تجي من المشغل الأصلي؛ هذا السطر يضمن ربطه
extern crate p2l_runtime;
use jni::objects::{JByteArray, JByteBuffer, JClass, JFloatArray};
use jni::sys::{jboolean, jfloat, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::ffi::{c_char, CStr, CString};
use std::sync::Mutex;

#[repr(C)]
pub struct P2lRig {
    _p: [u8; 0],
}
extern "C" {
    fn p2l_rig_load(bytes: *const u8, len: usize, error: *mut c_char, cap: usize) -> *mut P2lRig;
    fn p2l_rig_free(rig: *mut P2lRig);
    fn p2l_rig_failure(rig: *const P2lRig) -> *const c_char;
    fn p2l_version() -> *const c_char;
    fn p2l_canvas(rig: *const P2lRig, w: *mut f32, h: *mut f32);
    fn p2l_parameter_count(rig: *const P2lRig) -> u32;
    fn p2l_parameter_id(rig: *const P2lRig, i: u32) -> *const c_char;
    fn p2l_parameter_name(rig: *const P2lRig, i: u32) -> *const c_char;
    fn p2l_parameter_range(rig: *const P2lRig, i: u32, min: *mut f32, max: *mut f32, def: *mut f32) -> bool;
    fn p2l_parameter_values(rig: *mut P2lRig) -> *mut f32;
    fn p2l_set_parameter(rig: *mut P2lRig, i: u32, v: f32);
    fn p2l_update(rig: *mut P2lRig, dt: f32);
    fn p2l_clip_count(rig: *const P2lRig) -> u32;
    fn p2l_clip_name(rig: *const P2lRig, i: u32) -> *const c_char;
    fn p2l_clip_id(rig: *const P2lRig, i: u32) -> *const c_char;
    fn p2l_play(rig: *mut P2lRig, i: i32);
    fn p2l_clip_playing(rig: *const P2lRig) -> i32;
    fn p2l_behaviors(rig: *mut P2lRig, flags: u32);
    fn p2l_look_at(rig: *mut P2lRig, x: f32, y: f32);
    fn p2l_render(rig: *mut P2lRig, rgba: *mut u8, w: u32, h: u32, transform: *const f32, flags: u32) -> bool;
    fn p2l_physics_reset(rig: *mut P2lRig);
}

static LAST_ERROR: Mutex<String> = Mutex::new(String::new());

fn rig(h: jlong) -> *mut P2lRig {
    h as usize as *mut P2lRig
}
fn cstr(p: *const c_char) -> String {
    if p.is_null() {
        String::new()
    } else {
        unsafe { CStr::from_ptr(p) }.to_string_lossy().into_owned()
    }
}
fn jstr(env: &mut JNIEnv, s: String) -> jstring {
    env.new_string(s).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_version(mut env: JNIEnv, _: JClass) -> jstring {
    let v = cstr(unsafe { p2l_version() });
    jstr(&mut env, v)
}

/// يحمّل ملف .p2lrt من البايتات؛ 0 عند الفشل (السبب بـ lastError).
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_load(env: JNIEnv, _: JClass, data: JByteArray) -> jlong {
    let bytes = match env.convert_byte_array(&data) {
        Ok(b) => b,
        Err(e) => {
            *LAST_ERROR.lock().unwrap() = e.to_string();
            return 0;
        }
    };
    let mut err = vec![0 as c_char; 512];
    let r = unsafe { p2l_rig_load(bytes.as_ptr(), bytes.len(), err.as_mut_ptr(), err.len()) };
    if r.is_null() {
        *LAST_ERROR.lock().unwrap() = cstr(err.as_ptr());
        return 0;
    }
    r as usize as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_lastError(mut env: JNIEnv, _: JClass) -> jstring {
    let e = LAST_ERROR.lock().unwrap().clone();
    jstr(&mut env, e)
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_failure(mut env: JNIEnv, _: JClass, h: jlong) -> jstring {
    let f = cstr(unsafe { p2l_rig_failure(rig(h)) });
    jstr(&mut env, f)
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_free(_: JNIEnv, _: JClass, h: jlong) {
    if h != 0 {
        unsafe { p2l_rig_free(rig(h)) }
    }
}

/// [عرض، ارتفاع] اللوحة بالبكسل.
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_canvas<'a>(env: JNIEnv<'a>, _: JClass, h: jlong) -> JFloatArray<'a> {
    let (mut w, mut hh) = (0f32, 0f32);
    unsafe { p2l_canvas(rig(h), &mut w, &mut hh) };
    let a = env.new_float_array(2).unwrap();
    env.set_float_array_region(&a, 0, &[w, hh]).unwrap();
    a
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_parameterCount(_: JNIEnv, _: JClass, h: jlong) -> jint {
    unsafe { p2l_parameter_count(rig(h)) as jint }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_parameterId(mut env: JNIEnv, _: JClass, h: jlong, i: jint) -> jstring {
    let s = cstr(unsafe { p2l_parameter_id(rig(h), i as u32) });
    jstr(&mut env, s)
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_parameterName(mut env: JNIEnv, _: JClass, h: jlong, i: jint) -> jstring {
    let s = cstr(unsafe { p2l_parameter_name(rig(h), i as u32) });
    jstr(&mut env, s)
}
/// [أدنى، أعلى، افتراضي، الحالي]
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_parameterRange<'a>(env: JNIEnv<'a>, _: JClass, h: jlong, i: jint) -> JFloatArray<'a> {
    let (mut lo, mut hi, mut d) = (0f32, 0f32, 0f32);
    let r = rig(h);
    let mut cur = f32::NAN;
    unsafe {
        p2l_parameter_range(r, i as u32, &mut lo, &mut hi, &mut d);
        let vals = p2l_parameter_values(r);
        if !vals.is_null() && (i as u32) < p2l_parameter_count(r) {
            cur = *vals.add(i as usize);
        }
    }
    let a = env.new_float_array(4).unwrap();
    env.set_float_array_region(&a, 0, &[lo, hi, d, cur]).unwrap();
    a
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_setParameter(_: JNIEnv, _: JClass, h: jlong, i: jint, v: jfloat) {
    unsafe { p2l_set_parameter(rig(h), i as u32, v) }
}

#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_clipCount(_: JNIEnv, _: JClass, h: jlong) -> jint {
    unsafe { p2l_clip_count(rig(h)) as jint }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_clipName(mut env: JNIEnv, _: JClass, h: jlong, i: jint) -> jstring {
    let mut s = cstr(unsafe { p2l_clip_name(rig(h), i as u32) });
    if s.is_empty() {
        s = cstr(unsafe { p2l_clip_id(rig(h), i as u32) });
    }
    jstr(&mut env, s)
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_play(_: JNIEnv, _: JClass, h: jlong, i: jint) {
    unsafe { p2l_play(rig(h), i) }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_playing(_: JNIEnv, _: JClass, h: jlong) -> jint {
    unsafe { p2l_clip_playing(rig(h)) }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_behaviors(_: JNIEnv, _: JClass, h: jlong, flags: jint) {
    unsafe { p2l_behaviors(rig(h), flags as u32) }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_lookAt(_: JNIEnv, _: JClass, h: jlong, x: jfloat, y: jfloat) {
    unsafe { p2l_look_at(rig(h), x, y) }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_resetPhysics(_: JNIEnv, _: JClass, h: jlong) {
    unsafe { p2l_physics_reset(rig(h)) }
}
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_update(_: JNIEnv, _: JClass, h: jlong, dt: jfloat) {
    unsafe { p2l_update(rig(h), dt) }
}

/// يرسم آخر تقييم بالراسم البرمجي الأصلي إلى [buf] (RGBA مضروب بألفا، مثل ARGB_8888 بالأندرويد)،
/// واللوحة تنحجم وتتوسط جوة width×height.
#[no_mangle]
pub extern "system" fn Java_com_shakhbat_psd2live_P2lNative_render(env: JNIEnv, _: JClass, h: jlong, buf: JByteBuffer, width: jint, height: jint) -> jboolean {
    let (Ok(ptr), Ok(cap)) = (env.get_direct_buffer_address(&buf), env.get_direct_buffer_capacity(&buf)) else {
        return JNI_FALSE;
    };
    let (w, hh) = (width.max(1) as u32, height.max(1) as u32);
    if cap < (w * hh * 4) as usize {
        return JNI_FALSE;
    }
    let r = rig(h);
    let (mut cw, mut ch) = (0f32, 0f32);
    unsafe { p2l_canvas(r, &mut cw, &mut ch) };
    if cw <= 0.0 || ch <= 0.0 {
        return JNI_FALSE;
    }
    let s = (w as f32 / cw).min(hh as f32 / ch);
    let t = [s, 0.0, 0.0, s, (w as f32 - cw * s) / 2.0, (hh as f32 - ch * s) / 2.0];
    unsafe { std::ptr::write_bytes(ptr, 0, (w * hh * 4) as usize) };
    if unsafe { p2l_render(r, ptr, w, hh, t.as_ptr(), 0) } {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

/// اختبار بدون JVM: يستعمله اختبار المضيف حتى يتأكد إن الجسر يحمّل ويرسم ملف .p2lrt حقيقي.
pub fn render_file_for_test(bytes: &[u8], w: u32, h: u32, seconds: f32) -> Result<(Vec<u8>, usize, usize), String> {
    let mut err = vec![0 as c_char; 512];
    let r = unsafe { p2l_rig_load(bytes.as_ptr(), bytes.len(), err.as_mut_ptr(), err.len()) };
    if r.is_null() {
        return Err(cstr(err.as_ptr()));
    }
    let clips = unsafe { p2l_clip_count(r) } as usize;
    if clips > 0 {
        unsafe { p2l_play(r, 0) };
    }
    let mut t = 0.0;
    while t < seconds {
        unsafe { p2l_update(r, 1.0 / 30.0) };
        t += 1.0 / 30.0;
    }
    let mut px = vec![0u8; (w * h * 4) as usize];
    let (mut cw, mut ch) = (0f32, 0f32);
    unsafe { p2l_canvas(r, &mut cw, &mut ch) };
    let s = (w as f32 / cw).min(h as f32 / ch);
    let tr = [s, 0.0, 0.0, s, (w as f32 - cw * s) / 2.0, (h as f32 - ch * s) / 2.0];
    let ok = unsafe { p2l_render(r, px.as_mut_ptr(), w, h, tr.as_ptr(), 1) };
    let params = unsafe { p2l_parameter_count(r) } as usize;
    unsafe { p2l_rig_free(r) };
    let _ = CString::new("");
    if !ok {
        return Err("p2l_render failed".into());
    }
    Ok((px, params, clips))
}
