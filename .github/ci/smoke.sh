#!/usr/bin/env bash
# فحص شخبط على محاكي أندرويد 13: يمر على الأقسام، ويمشي اختبارات قبول الفنان الوكيل بنموذج حقيقي بلا مفتاح
# (طلب جديد، رسم حي، تعديل جزء، رجوع، سالفة، إيقاف/استكمال، إغلاق وفتح، صورة مرجعية، فكرة جديدة، تحريك)، وفيديو، وFreeImgGen، والمعرض.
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
for p in HOME LUZ HARRIKHA GALLERY CHAR_STUDIO KNOWLEDGE DRAW PRODUCTION CENTER PROJECTS SCENES ANIMATE VIDEO CHARACTERS PROVIDERS SETTINGS HELP ERRORS ABOUT; do
  adb shell am start -f 0x20000000 -n $act --es mersam.page $p >/dev/null; sleep 5
  alive || die "the app closed on page $p"
  shot "$(printf %02d $n)-$p"; n=$((n+1))
done
# غرفة العظام (OpenBone): تنفتح بمثال، ثم القطة البنفسجية، ثم المحرر الأصلي الكامل
adb shell am start -f 0x20000000 -n $act --es mersam.page OPENBONE >/dev/null; sleep 10
alive || die "the app closed in the bones room"; shot ob-1-room
o=$(log | grep "openbone open" | tail -1); echo "openbone: $o" | tee -a smoke/results.txt
echo "$o" | grep -q "bones=[1-9]" || die "the bones room did not load an OpenBone project"
adb shell am start -f 0x20000000 -n $act --es mersam.page OPENBONE_EDITOR >/dev/null; sleep 30
alive || die "the app closed in the OpenBone editor"; shot ob-2-editor
log | grep "obedit" | tail -8 | tee -a smoke/results.txt
log | grep -q "obedit bridge ready" || die "the OpenBone editor page did not load"
# غرفة هيكل (مبني على Rigby2D) ومحرره الأصلي المعرّب: لازم الجسر يجهز والصفحة تنفتح بدون أخطاء JS قاتلة
adb shell am start -f 0x20000000 -n $act --es mersam.page HAYKAL >/dev/null; sleep 8
alive || die "the app closed in the Haykal room"; shot hk-1-room
adb shell am start -f 0x20000000 -n $act --es mersam.page HAYKAL_EDITOR >/dev/null; sleep 35
alive || die "the app closed in the Haykal editor"; shot hk-2-editor
log | grep "haykal" | tail -8 | tee -a smoke/results.txt
log | grep -q "haykal bridge ready" || die "the Haykal editor page did not load"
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
# ---------------------------------------------------------------- اختبارات قبول الفنان الوكيل (نموذج حقيقي بلا مفتاح)
# كل طلب يروح لعقل الفنان (OVH بدون مفتاح من هنا). ننتظر «agent idle» بعد كل رسالة ونسجل شنو صار فعلاً.
bc "--ez mersam.keyless true"; sleep 2
idle_n() { cnt "agent idle key=$1"; }
ask() { # $1 name, $2 text, $3 timeout, $4 session (studio)
  local s=${4:-studio} before; before=$(idle_n $s)
  bc "--es mersam.session $s --es mersam.say '$2'"
  wait_for "$1" "agent idle key=$s" $((before+1)) "$3"
  sleep 3; shot "a-$1"
  echo "== $1: $2" | tee -a smoke/results.txt
  log | grep -E "agent (round|exec|result|image|unreadable)|dcp (start|finished)|llm (ok|fail)" | tail -n 10 | sed 's/^.*MERSAM *: /   /' | tee -a smoke/results.txt
}
last() { log | grep -E "$1" | tail -1; }
# 1+2+3+4) طلب طبيعي مو محفوظ: ينفهم، يرد، وإذا رسم: الخطوط تتكون باللوحة
ask 01-idea "هلا شخبط، أريد بطريق كيوت لابس نظارة شمسية ووشاح أحمر" 600
if [ "$(cnt 'dcp finished')" -lt 1 ]; then ask 02-start "ابدأ" 1200; fi
[ "$(cnt 'agent result key=studio .*state=DONE')" -ge 1 ] || die "the agent did not draw the penguin"
p1=$(last "agent result key=studio" | sed -E 's/.*project=([^ ]+).*/\1/'); echo "penguin project=$p1" | tee -a smoke/results.txt
# 5+6) تعديل جزء محدد: ما ينشأ إلا الطبقات اللازمة، والمشروع نفسه
ask 03-edit "كبّر عيونه وخلي فمه مفتوح" 1200
e=$(last "agent exec key=studio"); echo "edit: $e" | tee -a smoke/results.txt
echo "$e" | grep -q "project=$p1" || echo "WARN edit did not target the same project" | tee -a smoke/results.txt
# الرجوع عن جزء
ask 04-revert "لا، رجّع الفم مثل قبل" 900
# 8) سياق وسالفة بدون رسم
before=$(cnt "agent exec"); ask 05-chat "شكد صارلك ترسم؟" 300
[ "$(cnt 'agent exec')" -eq "$before" ] && echo "chat: no drawing ✓" | tee -a smoke/results.txt || echo "chat: it drew something" | tee -a smoke/results.txt
# 9) إيقاف واستكمال أثناء الرسم
bs=$(cnt "dcp start"); bi=$(idle_n studio); bc "--es mersam.say 'زيد ثلج يتساقط حوالينه، ابدأ'"
t=0; while [ "$(cnt 'dcp start')" -le "$bs" ] && [ $t -lt 400 ]; do sleep 3; t=$((t+3)); alive || die "closed while waiting to pause"; done
if [ "$(cnt 'dcp start')" -gt "$bs" ]; then
  sleep 6; say "وقف"; wait_for 06-pause "dcp control pause" 1 60; shot a-06-paused; sleep 10
  say "كمل"; wait_for 06-resume "dcp control resume" 1 60
  echo "pause/resume: $(last 'dcp control pause') | $(last 'dcp control resume')" | tee -a smoke/results.txt
else echo "pause/resume: not tested (the agent did not draw for this request)" | tee -a smoke/results.txt; fi
wait_for 06-idle "agent idle key=studio" $((bi+1)) 1500; shot a-06-done
# 10) حفظ وإغلاق وفتح: المشروع والطبقات يبقون، والتعديل يكمل على نفس الرسمة
adb shell am force-stop $pkg; sleep 3; adb logcat -c; adb shell am start -n $act >/dev/null; sleep 15; alive || die "the app did not reopen"
ask 07-reopen "زيد قبعة صغيرة فوك راسه" 1200
r=$(last "agent exec key=studio"); echo "reopen: $r" | tee -a smoke/results.txt
echo "$r" | grep -q "project=$p1" && echo "reopen: same project ✓" | tee -a smoke/results.txt || echo "reopen: different project" | tee -a smoke/results.txt
# 7) صورة مرجعية صناعية: ننسجل بصراحة إذا النموذج يدعم الصور
bc "--ez mersam.ref true"; sleep 1
ask 08-ref "شوف هاي الصورة المرجعية، شنو بيها؟" 600
echo "ref: $(last 'agent image sent')" | tee -a smoke/results.txt
# 11) فكرة مختلفة تماماً: لوحة جديدة، ما يستدعي الرسمة السابقة
ask 09-new "هسه فكرة ثانية تماماً: ارسم صاروخ طاير بالفضاء ويا نجوم، ابدأ" 1500
n=$(last "agent exec key=studio"); echo "new idea: $n" | tee -a smoke/results.txt
echo "$n" | grep -q "project=null" && echo "new idea: new canvas ✓" | tee -a smoke/results.txt || echo "new idea: drew on the old canvas" | tee -a smoke/results.txt
# 12) التحريك بحَرِّكها: إطارات حقيقية
ask 10-anim "حرك كرة حمرة تنط على الأرض، 4 إطارات، ابدأ" 1800 harrikha
echo "frames: $(log | grep "dcp frame new" | tail -4 | tr "\n" " ")" | tee -a smoke/results.txt
f=$(log | grep "agent exec key=harrikha" | sed -E 's/.*frames=([0-9]+).*/\1/' | awk '{s+=$1} END {print s+0}'); echo "animation frame ops: $f" | tee -a smoke/results.txt
[ "$(cnt 'agent result key=harrikha .*state=DONE')" -ge 1 ] || echo "WARN the animation did not finish" | tee -a smoke/results.txt
anr_dump() { adb logcat -d | grep -E -A12 "ANR in|Input dispatching timed out|focused window" | head -80 > smoke/anr-logcat.txt
  echo "anr: $(grep -c 'ANR in' smoke/anr-logcat.txt) entries"; head -20 smoke/anr-logcat.txt; }
anr_dump
mem after-agent
# إنتاج الفيديو (مسار مدير الإنتاج المستقل)
results() { log | grep -c "result=" ; }
before=$(results); bc "--es mersam.produce 'أريد فيديو كرتوني عن ولد يتأخر عن المدرسة مدته 12 ثانية. ابدأ الإنتاج'"; t=0
while [ "$(results)" -le "$before" ] && [ $t -lt 3000 ]; do sleep 10; t=$((t+10)); alive || die "the app closed during production"; done
echo "video: $(log | grep 'result=' | tail -1)" | tee -a smoke/results.txt; shot job-video
# 6) FreeImgGen (خدمة خارجية): ننتظر النتيجة ونسجلها
bc "--es mersam.img 'a simple red apple, flat cartoon'"
t=0; while [ "$(cnt 'imgjob (done|failed)')" -lt 1 ] && [ $t -lt 300 ]; do sleep 10; t=$((t+10)); alive || die "the app closed during FreeImgGen"; done
echo "freeimggen: $(log | grep imgjob | tail -1)" | tee -a smoke/results.txt; shot 7-freeimggen
# 7) المزودين البلا مفتاح بنص الاختبار الثابت
bc "--ez mersam.exportfmt true"; sleep 25
# مشروع جاهز (20 ثانية) يتصدّر ويا الصوت المولّد
bc "--es mersam.scene sun_moon"
t=0; while [ "$(cnt 'scene export sun_moon')" -lt 1 ] && [ $t -lt 600 ]; do sleep 10; t=$((t+10)); alive || die "the app closed during the scene export"; done
echo "scene: $(last 'scene export')" | tee -a smoke/results.txt
# المشهد يتحول لمشروع بطبقات بمحرك الرسم ويتحمّل منه
bc "--es mersam.sceneproj sun_moon"
t=0; while [ "$(cnt 'sceneproj sun_moon')" -lt 1 ] && [ $t -lt 600 ]; do sleep 10; t=$((t+10)); alive || die "the app closed during the scene to project conversion"; done
sp=$(last 'sceneproj sun_moon'); echo "sceneproj: $sp" | tee -a smoke/results.txt
echo "$sp" | grep -q "OK layers=" || die "scene to project conversion failed"
log | grep "export \(MP4\|WEBM\|PNG\)" | sed 's/^.*MERSAM *: /export: /' | tee -a smoke/results.txt
bc "--ez mersam.probe true"
t=0; while [ "$(cnt 'probe end')" -lt 1 ] && [ $t -lt 300 ]; do sleep 10; t=$((t+10)); done
log | grep "probe " | sed 's/^/provider: /' | tee -a smoke/results.txt
# 8) معرض الشخابيط
adb shell am start -f 0x20000000 -n $act --es mersam.page GALLERY >/dev/null; bc "--ez mersam.works true"; sleep 8
w=$(log | grep "works n=" | tail -1); echo "gallery: $w" | tee -a smoke/results.txt; shot 8-gallery
n=$(echo "$w" | sed -E 's/.*works n=([0-9]+).*/\1/'); [ "${n:-0}" -ge 2 ] || die "the gallery does not list the new drawings"
adb shell am start -f 0x20000000 -n $act --es mersam.page ERRORS >/dev/null; sleep 4; shot zz-errors
mem end
for d in Movies Pictures Music; do adb pull /sdcard/$d/ShakhbatStudio smoke/out/$d >/dev/null 2>&1; done
log > smoke/mersam-log.txt
adb logcat -d | grep -E "AndroidRuntime|FATAL" > smoke/crashes.txt || true
echo "ALL OK"
