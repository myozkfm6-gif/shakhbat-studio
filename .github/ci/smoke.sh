#!/usr/bin/env bash
# فحص شخبط على محاكي أندرويد 13: يمر على الأقسام، ويطلب من شخبط يرسم كلب (كلب فقط)، ويوقف ويكمل رسم قطة، ويصحح جزء،
# ويصمم شخصية ويعتمدها ويرسم ورقتها، ويحرك ويسوي فيديو قصير، ويجرب FreeImgGen والمزودين البلا مفتاح، ويعد أعمال المعرض.
# يفشل إذا انهار التطبيق أو فشل رسم أو إنتاج. الخدمات الخارجية (FreeImgGen والمزودين) تنسجل نتيجتها بدون ما تفشّل الفحص.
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
log() { adb logcat -d -s MERSAM:*; }
die() {
  echo "FAIL: $1"; adb logcat -d > smoke/logcat.txt; shot zz-fail
  echo "---- MERSAM log ----"; log | tail -80
  echo "---- crashes / errors ----"; adb logcat -d | grep -E "AndroidRuntime|FATAL|OutOfMemory|ANR in" | tail -60
  exit 1; }
mem() { adb shell dumpsys meminfo $pkg | grep -E "TOTAL PSS|TOTAL RSS|TOTAL:" | head -2 | tr -s ' ' | sed "s/^/  mem $1: /" | tee -a smoke/results.txt; }
alive || die "the app closed right after launch"
shot 00-home; mem start
n=1
for p in HOME MAKARI HARRIKHA GALLERY CHAR_STUDIO KNOWLEDGE DRAW PRODUCTION CENTER PROJECTS ANIMATE VIDEO CHARACTERS PROVIDERS SETTINGS HELP ERRORS ABOUT; do
  adb shell am start -f 0x20000000 -n $act --es mersam.page $p >/dev/null; sleep 5
  alive || die "the app closed on page $p"
  shot "$(printf %02d $n)-$p"; n=$((n+1))
done
# الأوامر تنرسل ببث (يوصل حتى لو المحرر فوق الدردشة)
bc() { adb shell "am broadcast -a com.shakhbat.SMOKE -p $pkg $1" >/dev/null; }
say() { bc "--es mersam.say '$1'"; }
cnt() { log | grep -cE "$1"; }
wait_for() { # $1 name, $2 regex, $3 count needed, $4 timeout
  local t=0
  while [ "$(cnt "$2")" -lt "$3" ]; do
    sleep 5; t=$((t+5))
    alive || die "the app closed during: $1"
    [ $((t % 30)) -eq 0 ] && { shot "w-$1-$(printf %03d $t)"; echo "  ...$1 ${t}s: $(log | grep -E 'dcp|artist|result=|imgjob|probe' | tail -1)"; }
    [ $t -ge "$4" ] && die "timeout during: $1"
  done
}
painted=0
paint() { # $1 name, $2 text, $3 timeout
  say "$2"; painted=$((painted+1))
  wait_for "$1" "dcp finished" $painted "$3"
  sleep 3; shot "paint-$1"
  local a l; a=$(log | grep "artist action" | tail -1); l=$(log | grep "dcp finished" | tail -1)
  echo "$1: $a | $l" | tee -a smoke/results.txt
  echo "$l" | grep -q "state=DONE" || die "painting did not finish: $1"
  echo "$l" | grep -q "failed=0 " || die "the engine rejected strokes: $1"
  adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 5; alive || die "the app closed when leaving the studio: $1"
}
# 1) كلب فقط
paint 1-dog "ارسم كلب" 900
log | grep "artist action" | tail -1 | grep -q "title=.*كلب" || die "the dog request did not become a dog drawing"
# 2) وقف وكمل أثناء رسم قطة
say "ارسم قطة"; painted=$((painted+1))
sleep 25
say "وقف"; wait_for 2-pause "dcp control pause" 1 60; shot paint-2-paused
c1=$(log | grep "dcp control pause" | tail -1); sleep 15
say "كمل"; wait_for 2-resume "dcp control resume" 1 60
wait_for 2-cat "dcp finished" $painted 900; sleep 3; shot paint-2-cat
l=$(log | grep "dcp finished" | tail -1); echo "2-pause-resume: $c1 | $l" | tee -a smoke/results.txt
echo "$l" | grep -q "state=DONE" || die "the cat did not finish after resume"
adb shell input keyevent 4; sleep 1; adb shell input keyevent 4; sleep 5
# 3) تصحيح موضعي: لون الجسم فقط
paint 3-fix "صلح لون الجسم للأزرق" 600
# 4) شخصية جديدة: اتفاق، اعتماد، ورقة زوايا
say "رسم شخصية ولد شعره اسود وقميص احمر اسمه سامي"; wait_for 4-draft "artist action=NewCharacter" 1 60
paint 4-sheet "ابدأ الرسم" 1500
# أي تعليق (ANR) لحد هنا: نسجله ويا آثار الخيوط حتى نعرف شنو علق خيط الواجهة
anr_dump() { adb logcat -d | grep -E -A12 "ANR in|Input dispatching timed out|focused window" | head -80 > smoke/anr-logcat.txt
  echo "---- anr reason ----"; head -30 smoke/anr-logcat.txt
  (adb root >/dev/null 2>&1; sleep 3; adb wait-for-device; adb shell 'ls -t /data/anr/ 2>/dev/null | head -3; for f in $(ls -t /data/anr/anr_* 2>/dev/null | head -1); do head -12 $f; grep -A60 "\"main\"" $f | head -80; done') > smoke/anr-trace.txt 2>&1 || true
  echo "anr: $(grep -c 'ANR in' smoke/anr-logcat.txt) entries"; head -40 smoke/anr-trace.txt; }
anr_dump
# 5) إنتاج: حركة وفيديو قصير
results() { log | grep -c "result=" ; }
produce() { local before; before=$(results); say "$2"; local t=0
  while [ "$(results)" -le "$before" ]; do sleep 10; t=$((t+10)); alive || die "the app closed during: $1"; [ $t -ge "$3" ] && die "timeout during: $1"; done
  sleep 3; shot "job-$1"; local line; line=$(log | grep "result=" | tail -1); echo "$1: $line" | tee -a smoke/results.txt
  echo "$line" | grep -q "result=DONE" || die "production failed: $1"; }
produce 5-walk "حرك الولد وهو يمشي" 1500
produce 6-video "أريد فيديو كرتوني عن ولد يتأخر عن المدرسة مدته 12 ثانية. ابدأ الإنتاج" 3000
mem after-work
# 6) FreeImgGen (خدمة خارجية): ننتظر النتيجة ونسجلها
bc "--es mersam.img 'a simple red apple, flat cartoon'"
t=0; while [ "$(cnt 'imgjob (done|failed)')" -lt 1 ] && [ $t -lt 300 ]; do sleep 10; t=$((t+10)); alive || die "the app closed during FreeImgGen"; done
echo "freeimggen: $(log | grep imgjob | tail -1)" | tee -a smoke/results.txt; shot 7-freeimggen
# 7) المزودين البلا مفتاح بنص الاختبار الثابت
bc "--ez mersam.probe true"
t=0; while [ "$(cnt 'probe end')" -lt 1 ] && [ $t -lt 300 ]; do sleep 10; t=$((t+10)); done
log | grep "probe " | sed 's/^/provider: /' | tee -a smoke/results.txt
# 8) معرض الشخابيط
adb shell am start -f 0x20000000 -n $act --es mersam.page GALLERY >/dev/null; bc "--ez mersam.works true"; sleep 8
w=$(log | grep "works n=" | tail -1); echo "gallery: $w" | tee -a smoke/results.txt; shot 8-gallery
n=$(echo "$w" | sed -E 's/.*works n=([0-9]+).*/\1/'); [ "${n:-0}" -ge 4 ] || die "the gallery does not list the new drawings"
adb shell am start -f 0x20000000 -n $act --es mersam.page ERRORS >/dev/null; sleep 4; shot zz-errors
mem end
for d in Movies Pictures Music; do adb pull /sdcard/$d/ShakhbatStudio smoke/out/$d >/dev/null 2>&1; done
log > smoke/mersam-log.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL" > smoke/crashes.txt || true
echo "ALL OK"
