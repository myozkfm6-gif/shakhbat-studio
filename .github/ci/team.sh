#!/usr/bin/env bash
# السيناريو 6: فريق الوكلاء الحقيقي على السيرفر يرسم شخصية، والتطبيق ينفذها بمحرك الرسم ضربة ضربة.
# يحتاج PAIR_BLOB (رمز ربط لمرة وحدة يطلعه سير العمل من السيرفر). يفشل إذا التطبيق انهار أو الفريق ما رسم.
set -u
pkg=com.shakhbat.studio
act=$pkg/com.mersam.android.ui.MersamActivity
mkdir -p smoke
adb install -r smoke.apk || exit 1
adb logcat -c
adb shell pm grant $pkg android.permission.POST_NOTIFICATIONS >/dev/null 2>&1
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1   # رسائل «Launcher isn't responding» مال المحاكي تغطي اللوحة
adb shell am start -n $act >/dev/null; sleep 20
alive() { adb shell pidof $pkg >/dev/null; }
shot() { adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1; sleep 1; adb exec-out screencap -p > "smoke/$1.png"; }
log() { adb logcat -d -s MERSAM:*; }
cnt() { log | grep -cE "$1"; }
die() { echo "FAIL: $1" | tee -a smoke/results.txt; shot zz-fail; log | tail -60; adb logcat -d | grep -E "AndroidRuntime|FATAL" | tail -30; exit 1; }
bc() { adb shell "am broadcast -a com.shakhbat.SMOKE -p $pkg $1" >/dev/null; }
alive || die "the app closed right after launch"
bc "--es mersam.pair $PAIR_BLOB"
t=0; until [ "$(cnt '^.*pair (ok|fail)')" -ge 1 ]; do sleep 3; t=$((t+3)); [ $t -ge 90 ] && die "pairing timed out"; done
log | grep -E "pair (ok|fail)" | sed 's/^.*MERSAM *: /  /' | tee -a smoke/results.txt
[ "$(cnt 'pair ok')" -ge 1 ] || die "pairing with the server failed"
ask() { # $1 name, $2 text, $3 timeout
  local before t=0; before=$(cnt "agent idle key=studio")
  bc "--es mersam.session studio --es mersam.say '$2'"
  while [ "$(cnt 'agent idle key=studio')" -le "$before" ]; do
    sleep 10; t=$((t+10)); alive || die "the app closed during $1"
    [ $((t % 60)) -eq 0 ] && { shot "w-$1-$(printf %04d $t)"; echo "  ...$1 ${t}s"; }
    [ $t -ge "$3" ] && die "timeout during $1"
  done
  sleep 3; shot "t-$1"
  echo "== $1: $2" | tee -a smoke/results.txt
  log | grep -E "team (result|failed)|agent (round|exec|result)" | tail -6 | sed 's/^.*MERSAM *: /   /' | tee -a smoke/results.txt
}
ask 01-character "ارسملي شخصية كرتونية جديدة اسمها زوزو، بنت صغيرة شعرها أحمر وتلبس فستان أصفر" 1500
T_TEAM=$(log | grep -m1 "team result key=studio" | sed -E "s/.*ms=([0-9]+).*/\1/"); echo "team time: $((${T_TEAM:-0} / 1000)) s" | tee -a smoke/results.txt
[ "$(cnt 'team result key=studio .*drawing=true')" -ge 1 ] || die "the agent team did not return a drawing"
[ "$(cnt 'agent result key=studio .*state=DONE')" -ge 1 ] || die "the engine did not finish the team drawing"
e=$(log | grep "agent exec key=studio" | head -1)
nl=$(echo "$e" | sed -E 's/.*newLayers=([0-9]+).*/\1/'); echo "layers created: $nl" | tee -a smoke/results.txt
[ "${nl:-0}" -ge 4 ] || die "the drawing was not split into layers (newLayers=$nl)"
alive || die "the app closed after drawing"
echo "SCENARIO6 PASS" | tee -a smoke/results.txt

# غرفة الاجتماعات: الوكلاء تكلموا ويا بعض أثناء الرسم
log | grep "meeting end" | tail -1 | sed 's/^.*MERSAM *: /  /' | tee -a smoke/results.txt
ml=$(log | grep "meeting end" | tail -1 | sed -E 's/.*lines=([0-9]+).*/\1/')
adb shell "am broadcast -a com.shakhbat.SMOKE -p $pkg --es mersam.page MEETING" >/dev/null; sleep 4; shot u-meeting
[ "${ml:-0}" -ge 2 ] && echo "MEETING PASS lines=$ml" | tee -a smoke/results.txt || echo "MEETING FAIL lines=${ml:-0}" | tee -a smoke/results.txt

# يكمل بالخلفية: نطلب رسم ونطلع من التطبيق فوراً
before=$(cnt "agent work end"); dn=$(cnt "agent result key=studio .*state=DONE")
bc "--es mersam.session studio --es mersam.say 'ارسم قطة صغيرة قاعدة'"
sleep 2; adb shell input keyevent KEYCODE_HOME; echo "== 02-background: left the app" | tee -a smoke/results.txt
t=0; until [ "$(cnt 'agent work end')" -gt "$before" ]; do sleep 10; t=$((t+10)); [ $t -ge 1500 ] && die "background: no reply while outside the app"; done
log | grep -E "agent work end|agent exec waits|agent work service" | tail -3 | sed 's/^.*MERSAM *: /  /' | tee -a smoke/results.txt
alive || die "background: the app process died while outside"
adb shell dumpsys notification --noredact 2>/dev/null | grep -c "shakhbat_replies" | sed 's/^/  reply notifications: /' | tee -a smoke/results.txt
shot v-notification-home
[ "$(cnt 'agent work end visible=false')" -ge 1 ] || die "background: the reply did not finish while outside the app"
adb shell am start -n $act >/dev/null; echo "  back in the app" | tee -a smoke/results.txt
t=0; until [ "$(cnt 'agent result key=studio .*state=DONE')" -gt "$dn" ] || [ "$(cnt 'agent exec waits')" -eq 0 -a $t -ge 30 ]; do sleep 5; t=$((t+5)); [ $t -ge 600 ] && break; done
sleep 3; shot w-background-done
echo "BACKGROUND PASS" | tee -a smoke/results.txt
