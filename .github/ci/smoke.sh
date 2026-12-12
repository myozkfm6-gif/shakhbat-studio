#!/usr/bin/env bash
# يثبت نسخة الاختبار على المحاكي، يمر على كل الأقسام، ويطلب من أدومي: رسمة (يرسمها بالفرشاة داخل المحرك)، سكتش، حركة، فيديو، وتعديل لون.
# يفشل إذا انهار التطبيق أو فشل أي إنتاج. الصور والملفات الناتجة تنحفظ في smoke/.
set -u
pkg=com.shakhbat.studio
act=$pkg/com.mersam.android.ui.MersamActivity
mkdir -p smoke/out
adb install -r smoke.apk || exit 1
adb logcat -c
adb shell am start -n $act >/dev/null
sleep 20
alive() { adb shell pidof $pkg >/dev/null; }
shot() { adb exec-out screencap -p > "smoke/$1.png"; }
die() {
  echo "FAIL: $1"; adb logcat -d > smoke/logcat.txt; shot zz-fail
  echo "---- MERSAM log ----"; adb logcat -d -s MERSAM:* | tail -80
  echo "---- crashes / errors ----"; adb logcat -d | grep -E "AndroidRuntime|FATAL|OutOfMemory|ANR in|com.mersam" | grep -vE " D | V " | tail -60
  exit 1; }
alive || die "the app closed right after launch"
shot 00-home
n=1
for p in MAKARI DRAW PRODUCTION CENTER PROJECTS ANIMATE VIDEO CHARACTERS BACKGROUNDS SOUNDS TEMPLATES PROVIDERS SETTINGS HELP ERRORS ABOUT; do
  adb shell am start -f 0x20000000 -n $act --es mersam.page $p >/dev/null; sleep 6
  alive || die "the app closed on page $p"
  shot "$(printf %02d $n)-$p"; n=$((n+1))
done
results() { adb logcat -d -s MERSAM:I | grep -c "result=" ; }
ask() { # $1 name, $2 text, $3 timeout seconds
  local before; before=$(results)
  adb shell am start -f 0x20000000 -n $act --es mersam.page MAKARI >/dev/null; sleep 2
  adb shell "am start -f 0x20000000 -n $act --es mersam.say '$2'" >/dev/null
  local t=0
  while [ "$(results)" -le "$before" ]; do
    sleep 10; t=$((t+10))
    alive || die "the app closed during: $1"
    [ $((t % 120)) -eq 0 ] && { shot "prog-$1-$t"; echo "  ...$1 ${t}s: $(adb logcat -d -s MERSAM:I | grep -E 'stage|reply|smoke' | tail -1)"; }
    [ $t -ge "$3" ] && die "timeout during: $1"
  done
  sleep 3; shot "job-$1"
  local line; line=$(adb logcat -d -s MERSAM:I | grep "result=" | tail -1)
  echo "$1: $line" | tee -a smoke/results.txt
  echo "$line" | grep -q "result=DONE" || die "production failed: $1"
}
painted() { adb logcat -d -s MERSAM:* | grep -cE "livepaint (finished|failed)"; }
paint_wait() { # $1 name, $2 how many paint jobs must have ended, $3 timeout: أدومي يرسم بالفرشاة داخل المحرك
  local t=0
  while [ "$(painted)" -lt "$2" ]; do
    sleep 10; t=$((t+10))
    alive || die "the app closed while Adomi was painting: $1"
    [ $((t % 30)) -eq 0 ] && { shot "paint-$1-$(printf %03d $t)"; echo "  ...paint $1 ${t}s: $(adb logcat -d -s MERSAM:* | grep livepaint | tail -1)"; }
    [ $t -ge "$3" ] && die "timeout while Adomi was painting: $1"
  done
  sleep 5; shot "paint-$1-done"
  local line; line=$(adb logcat -d -s MERSAM:* | grep -E "livepaint (finished|failed)" | tail -1)
  echo "paint $1: $line" | tee -a smoke/results.txt
  echo "$line" | grep -q "finished" || die "live painting failed: $1"
  echo "$line" | grep -q "stopped=false" || die "live painting stopped early: $1"
  echo "$line" | grep -q "failed=0 " || die "the engine rejected strokes: $1"
  # الرجوع مرتين من المحرر يحفظ المشروع ويرجع لمحادثة أدومي
  adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 6
  alive || die "the app closed when leaving the studio: $1"
  shot "paint-$1-back"
  adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -2
}
ask 1-image  "ارسم أدومي ومكاري بالحديقة" 600
paint_wait 1-image 1 1500
ask 2-sketch "ادومي ارسم سكتش لأدومي يركض" 600
paint_wait 2-sketch 2 1200
ask 3-walk   "حرك أدومي وهو يمشي" 1500
ask 4-rig    "جهز شخصية مكاري للتحريك" 1500
ask 5-video  "أريد فيديو كرتوني عن أدومي ومكاري يروحون للمدرسة ويتأخر أدومي مدته 20 ثانية باللهجة العراقية. أدومي ابدأ الإنتاج" 4200
ask 6-recolor "غير لون قميص أدومي للأزرق بكل المشاهد" 4200
adb shell am start -f 0x20000000 -n $act --es mersam.page ERRORS >/dev/null; sleep 4; shot zz-errors
for d in Movies Pictures Music; do adb pull /sdcard/$d/ShakhbatStudio smoke/out/$d >/dev/null 2>&1; done
ls -laR smoke/out | head -60
adb logcat -d -s MERSAM:I > smoke/mersam-log.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL" > smoke/crashes.txt || true
echo "ALL OK"
