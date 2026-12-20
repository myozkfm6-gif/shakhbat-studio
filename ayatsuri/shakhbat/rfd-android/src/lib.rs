//! بديل شخبط لـ rfd على الأندرويد.
//!
//! المحرر يطلب ملف بـ `FileDialog::new().add_filter(..).pick_file()` وينتظر مسار ملف. على الأندرويد ماكو
//! مسارات للملفات اللي يختارها المستخدم، فـ AyatsuriActivity (كوتلن) تفتح نافذة الأندرويد وتنسخ الملف لمجلد
//! داخلي باسمه الحقيقي وترجع مساره. بالحفظ ترجع مسار بمجلد داخلي، وتراقبه: كل ما المحرر يكتب الملف (أو يبدّله
//! بإعادة تسمية) تنسخه للمكان اللي اختاره المستخدم. نفس الشي للمجلدات.
//! الطلبات تنتظر (blocking) لأن المحرر يشتغل على خيط أياتسوري الأصلي، مو خيط واجهة الأندرويد.
use std::path::{Path, PathBuf};

#[derive(Clone, Debug, Default)]
pub struct FileDialog {
    title: String,
    filters: Vec<(String, Vec<String>)>,
    file_name: Option<String>,
    directory: Option<PathBuf>,
}

impl FileDialog {
    pub fn new() -> Self {
        Self::default()
    }

    pub fn add_filter(mut self, name: impl Into<String>, extensions: &[impl ToString]) -> Self {
        self.filters.push((name.into(), extensions.iter().map(|e| e.to_string()).collect()));
        self
    }

    pub fn set_file_name(mut self, file_name: impl Into<String>) -> Self {
        self.file_name = Some(file_name.into());
        self
    }

    pub fn set_directory<P: AsRef<Path>>(mut self, path: P) -> Self {
        self.directory = Some(path.as_ref().to_path_buf());
        self
    }

    pub fn set_title(mut self, title: impl Into<String>) -> Self {
        self.title = title.into();
        self
    }

    /// كل الامتدادات المسموحة، مفصولة بفواصل: الجافا يحولها لأنواع MIME.
    fn extensions(&self) -> String {
        let mut all: Vec<String> = self.filters.iter().flat_map(|(_, e)| e.iter().cloned()).collect();
        all.sort();
        all.dedup();
        all.join(",")
    }

    pub fn pick_file(self) -> Option<PathBuf> {
        bridge::call("shakhbatPickFile", &[&self.title, &self.extensions()], false)
            .and_then(|s| s.lines().next().map(PathBuf::from))
    }

    pub fn pick_files(self) -> Option<Vec<PathBuf>> {
        let s = bridge::call("shakhbatPickFile", &[&self.title, &self.extensions()], true)?;
        let v: Vec<PathBuf> = s.lines().filter(|l| !l.is_empty()).map(PathBuf::from).collect();
        if v.is_empty() { None } else { Some(v) }
    }

    pub fn pick_folder(self) -> Option<PathBuf> {
        bridge::call("shakhbatPickFolder", &[&self.title], false).map(PathBuf::from)
    }

    pub fn save_file(self) -> Option<PathBuf> {
        let name = self.file_name.clone().unwrap_or_default();
        bridge::call("shakhbatSaveFile", &[&self.title, &name, &self.extensions()], false).map(PathBuf::from)
    }
}

/// شخبط (مو من rfd): يفتح مكان مجلد بمدير ملفات الأندرويد. المجلد يكون مرآة لمجلد اختاره المستخدم،
/// فالنشاط يفتح المجلد الأصلي اللي اختاره.
pub fn shakhbat_reveal(path: &Path) {
    let _ = bridge::call("shakhbatReveal", &[&path.to_string_lossy()], false);
}

#[cfg(target_os = "android")]
mod bridge {
    use jni::objects::{JObject, JString, JValue};

    /// ينادي دالة بـ AyatsuriActivity تاخذ نصوص (وبالآخر boolean لاختيار عدة ملفات) وترجع نص أو null.
    pub fn call(method: &str, args: &[&str], multiple: bool) -> Option<String> {
        let ctx = ndk_context::android_context();
        // SAFETY: ndk-context يحمل الـ JavaVM ومرجع عام للنشاط طول عمر العملية (android-activity يضبطه).
        let vm = unsafe { jni::JavaVM::from_raw(ctx.vm().cast()) }.ok()?;
        let mut env = vm.attach_current_thread().ok()?;
        // SAFETY: مرجع عام للنشاط، ما نحذفه (JObject ما يحذف المرجع عند الإسقاط).
        let activity = unsafe { JObject::from_raw(ctx.context().cast()) };
        let strings: Vec<JObject> = args.iter().map(|a| env.new_string(a).map(JObject::from)).collect::<Result<_, _>>().ok()?;
        let mut sig = String::from("(");
        let mut values: Vec<JValue> = Vec::new();
        for s in &strings {
            sig.push_str("Ljava/lang/String;");
            values.push(JValue::Object(s));
        }
        if method == "shakhbatPickFile" {
            sig.push('Z');
            values.push(JValue::Bool(multiple as u8));
        }
        sig.push_str(")Ljava/lang/String;");
        let result = env.call_method(&activity, method, &sig, &values);
        if env.exception_check().unwrap_or(false) {
            let _ = env.exception_describe();
            let _ = env.exception_clear();
            return None;
        }
        let obj = result.ok()?.l().ok()?;
        if obj.is_null() {
            return None;
        }
        let text: String = env.get_string(&JString::from(obj)).ok()?.into();
        if text.is_empty() { None } else { Some(text) }
    }
}

#[cfg(not(target_os = "android"))]
mod bridge {
    /// خارج الأندرويد (اختبارات الحاسبة فقط) ماكو نوافذ.
    pub fn call(_method: &str, _args: &[&str], _multiple: bool) -> Option<String> {
        None
    }
}
