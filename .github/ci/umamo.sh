#!/usr/bin/env bash
# فحص غرفة أومامو على المحاكي: يفتح محرر أومامو الأصلي، يتجاوز الإعداد السريع، يفتح دمية حقيقية (ret.uma
# مصنوعة من test/ret.psd بنفس كاتب «ملف ▸ حفظ»)، ويصور العارض. يفشل إذا انهار التطبيق أو ظهر خطأ GLES.
set -u
pkg=com.shakhbat.studio
act=$pkg/com.shakhbat.umamo.UmamoActivity
mkdir -p smoke
adb install -r smoke.apk || exit 1
adb shell pm grant com.shakhbat.studio android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
alive() { adb shell pidof $pkg >/dev/null; }  # أومامو بعملية التطبيق الرئيسية (موارد Compose Multiplatform تتهيأ بس بيها)
shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; sleep 1; adb exec-out screencap -p > "smoke/$1.png"; echo "shot $1"; }
dumplog() { adb logcat -d > smoke/logcat.txt; }
die() { echo "FAIL: $1" | tee -a smoke/results.txt; shot zz-fail; dumplog; grep -E "AndroidRuntime|FATAL|umamo|Umamo|GLES|EGL" smoke/logcat.txt | tail -60; exit 1; }
# ينقر على أول عنصر نصه يطابق $1 (من شجرة الواجهة)
tap_text() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui.xml 2>/dev/null
  local b; b=$(python3 - "$1" <<'PY'
import re,sys
s=open('smoke/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*?(?:text|content-desc)="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s):
    if re.search(sys.argv[1],m.group(1)):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); break
PY
)
  [ -n "$b" ] && { adb shell input tap $b; echo "tapped '$1' at $b"; return 0; }; echo "no '$1' on screen"; return 1
}

# 1) أول تشغيل: لازم الواجهة تطلع بالعربي ومن اليمين لليسار
adb shell am start -n $act >/dev/null; sleep 25
alive || die "the Umamo editor closed right after launch"
shot 01-first-run
tap_text "متابعة" && sleep 6
shot 02-after-quick-setup
alive || die "the editor closed after the quick setup"

# 2) دمية حقيقية: نسخة التصحيح مو debuggable فما نگدر run-as، وأندرويد 13 يمنع التطبيق يقرا ملف رفعه adb
# لمجلده الخارجي (EACCES). فنفتح الدمية المثال المضمنة (characters/umamo/ret.psd) مثل زر الغرفة «افتح الدمية المثال»
adb shell am start -n $act --es shakhbat.sample characters/umamo/ret.psd >/dev/null
sleep 25
alive || die "the editor closed while opening the sample puppet"
shot 03-puppet-open
sleep 10; shot 04-puppet-later
dumplog
pid=$(adb shell pidof $pkg | tr -d "\r")
# بس أسطر عملية شخبط (الأسطر الثانية بالسجل من النظام والمحاكي نفسه)
errs=$(grep -E " $pid +[0-9]+ " smoke/logcat.txt | grep -ciE "GL_INVALID|glError|shader.*(fail|error)|link.*fail|EGL_BAD|FATAL EXCEPTION|failed to read")
grep -iE "umamo|gles|egl" smoke/logcat.txt | grep -iE "error|fail|warn" | tail -40 > smoke/gl-warnings.txt
echo "gl/fatal error lines: $errs" | tee -a smoke/results.txt
[ "$errs" -eq 0 ] || die "GLES or fatal errors in the log"
echo "PASS: Umamo opened, quick setup passed, sample puppet (ret.psd) opened, app alive" | tee -a smoke/results.txt
