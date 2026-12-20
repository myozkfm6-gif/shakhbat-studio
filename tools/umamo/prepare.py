#!/usr/bin/env python3
"""يجهّز نسخة عمل من أومامو (umamo/upstream، بدون لمس الأصل) مع طبقة شخبط:
- compileSdk/targetSdk = 36 (شخبط على AGP 8.13؛ أومامو الأصلي يطلب 37 بدون أي واجهة من 37).
- الخطوط: خطوط Noto CJK (80 م.ب) ما تنحمل بالـ APK؛ الصيني/الياباني/الكوري يرسمه خط النظام بأندرويد (Noto CJK موجود بالنظام).
- العربي: values-ar/strings.xml من umamo/shakhbat + "ar" بقائمة اللغات.
- ملفات أندرويد إضافية (umamo/shakhbat/src) تنسخ فوق المصدر.
الاستخدام: prepare.py <upstream> <shakhbat-overlay> <work-dir>
"""
import re, shutil, sys
from pathlib import Path

up, ov, work = map(Path, sys.argv[1:4])
work.mkdir(parents=True, exist_ok=True)

def sync(src: Path, dst: Path):
    # نسخ تزايدي: ملف يتغير بس إذا تغير محتواه، حتى Gradle ما يعيد البناء كل مرة
    seen = set()
    for f in src.rglob("*"):
        rel = f.relative_to(src)
        if rel.parts and rel.parts[0] in (".git", ".gradle", "build") or "build" in rel.parts[:3] and rel.parts[0] == "module" and "build" == rel.parts[2]:
            continue
        seen.add(rel)
        t = dst / rel
        if f.is_dir():
            t.mkdir(parents=True, exist_ok=True)
        elif not t.exists() or t.read_bytes() != f.read_bytes():
            t.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(f, t)
    return seen

def patch(rel: str, old: str, new: str, count=1):
    p = work / rel
    s = p.read_text(encoding="utf-8")
    if new in s and old not in s:
        return
    if s.count(old) != count:
        sys.exit(f"patch failed: {rel}: expected {count} of {old[:60]!r}, found {s.count(old)}")
    p.write_text(s.replace(old, new), encoding="utf-8")

sync(up, work)

# 1) SDK
patch("gradle/libs.versions.toml", 'android-compileSdk = "37"', 'android-compileSdk = "36"')
patch("gradle/libs.versions.toml", 'android-targetSdk = "37"', 'android-targetSdk = "36"')

# 2) الخطوط
t = "module/ui/src/commonMain/kotlin/org/umamo/ui/theme/Type.kt"
s = (work / t).read_text(encoding="utf-8")
s = re.sub(r"import org\.umamo\.ui\.resources\.noto_sans_cjk_\w+\n", "", s)
s = s.replace("\t\tFont(cjkFontFor(LocalAppLocale.current), FontWeight.Normal),\n", "")
s = s.replace("fun rememberCjkFontFamily(): FontFamily = FontFamily(Font(cjkFontFor(LocalAppLocale.current), FontWeight.Normal))",
              "fun rememberCjkFontFamily(): FontFamily = FontFamily.Default // شخبط: خط النظام (Noto CJK بأندرويد)")
# نحذف دالة cjkFontFor وما يتبعها (تشير لملفات الخطوط المستبعدة)
m = re.search(r"\n(/\*\*(?:(?!\*/).)*?\*/\n)?internal fun cjkFontFor\(", s, re.S)
if m:
    start = m.start()
    i = s.index("{", m.end()); depth = 0
    for j in range(i, len(s)):
        depth += s[j] == "{"; depth -= s[j] == "}"
        if depth == 0: break
    s = s[:start] + "\n" + s[j + 1:]
    # دوال مساعدة خاصة بقيت بلا استخدام نحذفها إذا كانت تشير لخطوط CJK
    s = re.sub(r"\n(/\*\*(?:(?!\*/).)*?\*/\n)?private fun \w+\([^)]*\): FontResource =(?:(?!\n\n).)*", "", s, flags=re.S)
(work / t).write_text(s, encoding="utf-8")
assert "noto_sans_cjk" not in s, "Type.kt still references CJK fonts"
for f in (work / "module/ui/src/commonMain/composeResources/font").glob("noto_sans_cjk_*"):
    f.unlink()
(work / "module/ui/src/commonTest/kotlin/org/umamo/ui/theme/CjkFontSelectionTest.kt").unlink(missing_ok=True)

# 3) العربي
patch("module/ui/src/commonMain/kotlin/org/umamo/ui/l10n/AppLocale.kt",
      '\t\t"en" to "English",\n', '\t\t"en" to "English",\n\t\t"ar" to "العربية",\n')

# 3ب) العربية افتراضية بأول تشغيل داخل شخبط (الاختبارات الأصلية تمرر لغاتها صراحة فما تتأثر)،
#     واتجاه الواجهة من اليمين لليسار للعربي: CMP على الأندرويد ياخذ الاتجاه من إعدادات الجهاز مو من Locale.
patch("module/ui/src/commonMain/kotlin/org/umamo/ui/SettingsProvider.kt",
      "systemTags: List<String> = systemLanguageTags()", 'systemTags: List<String> = listOf("ar") + systemLanguageTags()')
patch("module/ui/src/commonMain/kotlin/org/umamo/ui/l10n/AppLocale.kt",
      "\tCompositionLocalProvider(LocalAppLocale provides languageTag) {",
      "\tval shakhbatDirection = if (languageTag.substringBefore('-').lowercase() in setOf(\"ar\", \"fa\", \"he\", \"ur\")) " +
      "androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr\n" +
      "\tCompositionLocalProvider(LocalAppLocale provides languageTag, androidx.compose.ui.platform.LocalLayoutDirection provides shakhbatDirection) {")

# 4) طبقة شخبط
if ov.exists():
    sync(ov, work)

# 5) عارض الأندرويد: ملفات العارض الأصلية بسطح المكتب (خدمة offscreen، محرك الرسم، السجل، الالتقاط...) تتولد
#    هنا بحزمة أندرويد، والفرق الوحيد: GLES بدل LWJGL، وسياق EGL (من umamo/shakhbat/android-viewport) بدل GLFW.
src = up / "app/desktop/src/jvmMain/kotlin/org/umamo/editor/desktop/viewport"
out = work / "shakhbat-android-viewport/org/umamo/editor/android/viewport"
out.mkdir(parents=True, exist_ok=True)
SKIP = {"GlfwOffscreenGlContext.kt", "MacAppDelegate.kt", "OffscreenGlContext.kt"}
made = set()
for f in sorted(src.glob("*.kt")):
    if f.name in SKIP:
        continue
    t = f.read_text(encoding="utf-8")
    t = t.replace("package org.umamo.editor.desktop.viewport", "package org.umamo.editor.android.viewport")
    t = t.replace("import org.lwjgl.opengl.GL11\n", "import android.opengl.GLES30\n").replace("GL11.glFinish()", "GLES30.glFinish()")
    t = t.replace("import org.umamo.render.gl.GlRenderDevice", "import org.umamo.render.gles.GlesRenderDevice").replace("GlRenderDevice()", "GlesRenderDevice()")
    assert "org.lwjgl" not in t and "org.umamo.editor.desktop" not in t, f.name
    t = "// مولّد من أومامو الأصلي (app/desktop/.../viewport/%s) بـ tools/umamo/prepare.py — لا تعدله يدوياً.\n" % f.name + t
    dst = out / f.name
    if not dst.exists() or dst.read_text(encoding="utf-8") != t:
        dst.write_text(t, encoding="utf-8")
    made.add(f.name)
for f in (ov / "android-viewport/org/umamo/editor/android/viewport").glob("*.kt"):
    dst = out / f.name
    if not dst.exists() or dst.read_bytes() != f.read_bytes():
        shutil.copy2(f, dst)
    made.add(f.name)
for f in out.glob("*.kt"):
    if f.name not in made:
        f.unlink()
print("umamo work ready:", work, "viewport files:", len(made))
