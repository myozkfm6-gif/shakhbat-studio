#!/usr/bin/env python3
"""نسخة عمل أياتسوري للأندرويد: prepare.py <upstream> <overlay> <work>

المصدر الأصلي (ayatsuri/upstream) ما يتعدل. نسخة العمل = المصدر + طبقة شخبط:
  - apps/ayatsuri-android: غلاف eframe يبدأ من android_main (مثل apps/ayatsuri بالضبط).
  - shakhbat/rfd-android: نفس واجهة rfd بنوافذ ملفات الأندرويد، مربوط بـ [patch.crates-io].
  - assets/i18n/ar.json والعربية بقائمة اللغات.
"""
import shutil, sys
from pathlib import Path

up, ov, work = (Path(a).resolve() for a in sys.argv[1:4])
SKIP = {".git", "target"}

def sync(src: Path, dst: Path):
    for f in src.rglob("*"):
        if any(p in SKIP for p in f.relative_to(src).parts):
            continue
        t = dst / f.relative_to(src)
        if f.is_dir():
            t.mkdir(parents=True, exist_ok=True)
        elif not t.exists() or t.read_bytes() != f.read_bytes():
            t.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(f, t)

def patch(rel: str, old: str, new: str):
    p = work / rel
    s = p.read_text(encoding="utf-8")
    if new in s and old not in s:
        return
    if s.count(old) != 1:
        sys.exit(f"patch failed: {rel}: expected 1 of {old[:60]!r}, found {s.count(old)}")
    p.write_text(s.replace(old, new), encoding="utf-8")

sync(up, work)
# طبقة شخبط
sync(ov / "ayatsuri-android", work / "apps/ayatsuri-android")
sync(ov / "rfd-android", work / "shakhbat/rfd-android")
if (ov / "i18n").exists():
    sync(ov / "i18n", work / "assets/i18n")
    patch("crates/editor/src/i18n.rs",
          '    ("af", "Afrikaans", include_str!("../../../assets/i18n/af.json")),\n',
          '    ("ar", "العربية", include_str!("../../../assets/i18n/ar.json")),\n    ("af", "Afrikaans", include_str!("../../../assets/i18n/af.json")),\n')
    # العربي أول لغة على الأندرويد (مثل أومامو)؛ المستخدم يگدر يبدلها من الإعدادات
    patch("crates/editor/src/i18n.rs",
          "    let wants = sys_locale::get_locales().collect::<Vec<_>>();\n",
          "    let mut wants = sys_locale::get_locales().collect::<Vec<_>>();\n    if cfg!(target_os = \"android\") {\n        wants.insert(0, \"ar\".into());\n    }\n")
# خطوط إضافية (الخط العربي على الأندرويد): install() تعيد بناء الخطوط كل ما تتبدل الإعدادات (الوضع الداكن، الحجم)
# فالخط المضاف بـ ctx.add_font يضيع وتطلع الحروف مربعات. نسجّله هنا فينضاف ويه كل بناء.
patch("crates/editor/src/theme.rs",
      "    ctx.set_fonts(fonts);\n}\n",
      "    for (name, data) in EXTRA_FONTS.lock().map(|g| g.clone()).unwrap_or_default() {\n"
      "        fonts.font_data.insert(name.clone(), std::sync::Arc::new(egui::FontData::from_static(data)));\n"
      "        if let Some(list) = fonts.families.get_mut(&egui::FontFamily::Proportional) { list.insert(0, name.clone()); }\n"
      "        if let Some(list) = fonts.families.get_mut(&egui::FontFamily::Monospace) { list.push(name.clone()); }\n"
      "    }\n"
      "    ctx.set_fonts(fonts);\n}\n\n"
      "/// شخبط: خطوط تنضاف بكل install() (أولها بالخط العادي، وآخرها بخط الكود).\n"
      "static EXTRA_FONTS: std::sync::Mutex<Vec<(String, &'static [u8])>> = std::sync::Mutex::new(Vec::new());\n\n"
      "/// شخبط: يسجّل خط يبقى ثابت مهما انعاد بناء الخطوط. ينادى قبل install().\n"
      "pub fn add_extra_font(name: &str, data: &'static [u8]) {\n"
      "    if let Ok(mut g) = EXTRA_FONTS.lock() && !g.iter().any(|(n, _)| n == name) { g.push((name.to_string(), data)); }\n"
      "}\n")
# فتح مجلد بمدير الملفات: الأندرويد ما بيه xdg-open، فيروح لنشاط أياتسوري
patch("crates/editor/src/windows/render.rs",
      "/// Show a folder in the system's file browser.\nfn open_folder(path: &std::path::Path) {",
      "/// Show a folder in the system's file browser.\n#[cfg(target_os = \"android\")]\nfn open_folder(path: &std::path::Path) {\n    rfd::shakhbat_reveal(path);\n}\n\n/// Show a folder in the system's file browser.\n#[cfg(not(target_os = \"android\"))]\nfn open_folder(path: &std::path::Path) {")
cargo = work / "Cargo.toml"
s = cargo.read_text(encoding="utf-8")
if 'rfd = { path = "shakhbat/rfd-android" }' not in s:
    head = "[patch.crates-io]\n"
    assert s.count(head) == 1, "Cargo.toml: expected one [patch.crates-io]"
    s = s.replace(head, head + '# شخبط: نوافذ ملفات الأندرويد بدل rfd (ما عنده نسخة أندرويد)\nrfd = { path = "shakhbat/rfd-android" }\n')
    cargo.write_text(s, encoding="utf-8")
lock = ov / "Cargo.lock"
if lock.exists():
    shutil.copyfile(lock, work / "Cargo.lock")
print("ayatsuri work ready:", work)
