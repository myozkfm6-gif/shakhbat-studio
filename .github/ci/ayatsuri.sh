#!/usr/bin/env bash
# فحص غرفة أياتسوري على المحاكي: يشغّل محرر Ayatsuri2D الأصلي (Rust + egui + wgpu) من نشاطه،
# ينتظر الرسم، يصور، ويفشل إذا انهار أو ما انفتح المعالج الرسومي.
set -u
pkg=com.shakhbat.studio
act=$pkg/com.shakhbat.ayatsuri.AyatsuriActivity
mkdir -p smoke
adb install -r smoke.apk || exit 1
adb shell pm grant com.shakhbat.studio android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
alive() { adb shell pidof $pkg >/dev/null; }
# أياتسوري يشتغل بعمليته الخاصة (:ayatsuri) حتى ثقله ما يعلّك الاستوديو
aya() { adb shell pidof $pkg:ayatsuri >/dev/null; }
shot() { sleep 1; adb exec-out screencap -p > "smoke/$1.png"; echo "shot $1"; }
dumplog() { adb logcat -d > smoke/logcat.txt; grep -iE "ayatsuri|wgpu|egui|eframe|RustPanic|panicked|FATAL|DEBUG +:" smoke/logcat.txt | tail -200 > smoke/ayatsuri-log.txt; }
die() { echo "FAIL: $1" | tee -a smoke/results.txt; shot zz-fail; dumplog; tail -80 smoke/ayatsuri-log.txt; exit 1; }

# النشاط مو مُصدَّر، فينفتح مثل المستخدم: من غرفة أياتسوري بزر «افتح محرر أياتسوري»
main=$pkg/com.mersam.android.ui.MersamActivity
tapText() { # يدوس أول عنصر نصه يحتوي $1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui.xml 2>/dev/null
  local b; b=$(python3 - "$1" <<'PY'
import re, sys
s=open('smoke/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s):
    if sys.argv[1] in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); break
PY
)
  [ -n "$b" ] || return 1
  adb shell input tap $b
}
adb shell am start -n $main >/dev/null; sleep 15
adb shell am start -f 0x20000000 -n $main --es mersam.page AYATSURI >/dev/null; sleep 6
shot 00-ayatsuri-room
tapText "افتح محرر أياتسوري" || die "no open-editor button in the Ayatsuri room"
sleep 40
aya || die "the Ayatsuri editor closed right after launch"
shot 01-start
sleep 20; shot 02-later
aya || die "the editor closed while running"
# نقرة بالوسط (تسد شاشة البداية/الحوار إذا موجود) وبعدها صورة ثانية
adb shell input tap 540 1200; sleep 8; shot 03-after-tap
aya || die "the editor closed after a tap"
# الاستوديو نفسه يرد وأياتسوري شغال: نرجع له ونتأكد إنه يرسم شاشته بسرعة
adb shell am start -f 0x20000000 -n $main --es mersam.page ROOMS_MAX >/dev/null; sleep 4; shot 04-studio-while-ayatsuri
alive || die "the studio died while Ayatsuri runs"
grep -q "غرف max" <(adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml) || die "the studio did not answer while Ayatsuri runs (no Rooms max page)"
echo "PASS: the studio answers while Ayatsuri runs in its own process" | tee -a smoke/results.txt
dumplog
panics=$(grep -ciE "panicked at|RustPanic|FATAL EXCEPTION|signal 11|SIGSEGV|SIGABRT" smoke/logcat.txt)
echo "panic/crash lines: $panics" | tee -a smoke/results.txt
[ "$panics" -eq 0 ] || die "panic or crash in the log"
echo "PASS: Ayatsuri2D started, drew frames, still alive after a tap" | tee -a smoke/results.txt

# ── غرفة PSD2Live: مشغّل p2l_runtime الأصلي يشغّل دمية tml.p2lrt ──
adb shell am force-stop $pkg; adb logcat -c
adb shell am start -n $main >/dev/null; sleep 15
adb shell am start -f 0x20000000 -n $main --es mersam.page PSD2LIVE >/dev/null; sleep 6
shot 10-psd2live-room
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui.xml 2>/dev/null
b=$(python3 - <<'PY'
import re
s=open('smoke/ui.xml',encoding='utf-8',errors='ignore').read()
for m in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s):
    if 'تي إم إل' in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); break
PY
)
[ -n "$b" ] || die "no tml sample button in the PSD2Live room"
adb shell input tap $b; sleep 8; shot 11-psd2live-tml
sleep 4; shot 12-psd2live-tml-later
alive || die "the app closed while playing tml.p2lrt"
adb logcat -d > smoke/logcat-p2l.txt
grep -q "مكتبة المشغل ما انحملت" smoke/ui.xml && die "libshakhbat_p2l did not load"
p2lcrash=$(grep -ciE "FATAL EXCEPTION|UnsatisfiedLinkError|signal 11|SIGSEGV|SIGABRT" smoke/logcat-p2l.txt)
echo "psd2live crash lines: $p2lcrash" | tee -a smoke/results.txt
[ "$p2lcrash" -eq 0 ] || die "crash in the PSD2Live room"
python3 - <<'PY' || die "the PSD2Live player drew nothing"
from PIL import Image
a=Image.open('smoke/11-psd2live-tml.png').convert('RGB'); b=Image.open('smoke/12-psd2live-tml-later.png').convert('RGB')
w,h=a.size; box=(0,int(h*0.25),w,int(h*0.75))
ca=a.crop(box); cb=b.crop(box)
dark=sum(1 for p in ca.getdata() if sum(p)<600)
diff=sum(1 for p,q in zip(ca.getdata(),cb.getdata()) if abs(p[0]-q[0])+abs(p[1]-q[1])+abs(p[2]-q[2])>30)
print('drawn pixels',dark,'moving pixels',diff)
open('smoke/results.txt','a').write(f'psd2live drawn={dark} moving={diff}\n')
raise SystemExit(0 if dark>2000 and diff>50 else 1)
PY
echo "PASS: PSD2Live room played tml.p2lrt and it moves" | tee -a smoke/results.txt

# ── رقصة جاهزة: «رقصة الفيديو» على دمية السمكة السمينة (معاملات فريم بفريم + أذرع بعظمتين) ──
tapText "رقصة الفيديو" || die "no ready-dance button in the PSD2Live room"
sleep 3; shot 13-dance-a
sleep 1.2; shot 14-dance-b
alive || die "the app closed while dancing"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-dance.xml 2>/dev/null
grep -q "فريم" smoke/ui-dance.xml || die "the dance did not start (no frame counter)"
adb logcat -d > smoke/logcat-dance.txt
dcrash=$(grep -ciE "FATAL EXCEPTION|UnsatisfiedLinkError|signal 11|SIGSEGV|SIGABRT" smoke/logcat-dance.txt)
[ "$dcrash" -eq 0 ] || die "crash while dancing"
python3 - <<'PY' || die "the dance does not move"
from PIL import Image
a=Image.open('smoke/13-dance-a.png').convert('RGB'); b=Image.open('smoke/14-dance-b.png').convert('RGB')
w,h=a.size; box=(0,int(h*0.15),w,int(h*0.8))
ca=a.crop(box); cb=b.crop(box)
orange=sum(1 for p in ca.getdata() if p[0]>230 and 110<p[1]<170 and p[2]<70)
diff=sum(1 for p,q in zip(ca.getdata(),cb.getdata()) if abs(p[0]-q[0])+abs(p[1]-q[1])+abs(p[2]-q[2])>40)
print('orange',orange,'moving',diff)
open('smoke/results.txt','a').write(f'dance orange={orange} moving={diff}\n')
raise SystemExit(0 if orange>20000 and diff>800 else 1)
PY
echo "PASS: the ready dance plays in the PSD2Live room and moves" | tee -a smoke/results.txt

# ── «رقصة ستار لان»: تفتح دمية ستار لان (هيكل عظمي كامل) وترقص رقصة الفيديو على عظامها ──
tapText "رقصة ستار لان" || die "no Star Lan dance button"
sleep 8; shot 15-starlan-a
sleep 1.5; shot 16-starlan-b
alive || die "the app closed while Star Lan danced"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-starlan.xml 2>/dev/null
grep -q "رقصة ستار لان — فريم" smoke/ui-starlan.xml || die "the Star Lan dance did not start"
python3 - <<'PY' || die "the Star Lan dance does not move"
from PIL import Image
a=Image.open('smoke/15-starlan-a.png').convert('RGB'); b=Image.open('smoke/16-starlan-b.png').convert('RGB')
w,h=a.size; box=(0,int(h*0.15),w,int(h*0.85))
ca=a.crop(box); cb=b.crop(box)
orange=sum(1 for p in ca.getdata() if p[0]>230 and 110<p[1]<170 and p[2]<70)
diff=sum(1 for p,q in zip(ca.getdata(),cb.getdata()) if abs(p[0]-q[0])+abs(p[1]-q[1])+abs(p[2]-q[2])>40)
print('starlan orange',orange,'moving',diff)
open('smoke/results.txt','a').write(f'starlan orange={orange} moving={diff}\n')
raise SystemExit(0 if orange>20000 and diff>800 else 1)
PY
echo "PASS: Star Lan dances on her own bones in the PSD2Live room" | tee -a smoke/results.txt

# ── أداة synfig الأصلية (سطر الأوامر) على المحاكي: ترسم walk.sifz لصورة PNG بنفس النواة والوحدات ──
cli=build/synfig-work/cli/x86_64/synfig
if [ -f "$cli" ]; then
  adb shell rm -rf /data/local/tmp/syn; adb shell mkdir -p /data/local/tmp/syn
  for f in app/build/generated/synfig-jni/x86_64/*.so "$cli" app/src/main/assets/characters/synfig/walk.sifz; do adb push "$f" /data/local/tmp/syn/ >/dev/null; done
  printf 'lyr_std\nlyr_freetype\nmod_png\nmod_gif\nmod_svg\nmod_jpeg\nmod_ppm\nmod_bmp\nmod_filter\nmod_geometry\nmod_gradient\nmod_noise\nmod_particle\nmod_openexr\nmod_dv\nmod_ffmpeg\nmod_imagemagick\nmod_yuv420p\nmod_example\n' > smoke/synfig_modules.cfg
  adb push smoke/synfig_modules.cfg /data/local/tmp/syn/ >/dev/null
  adb shell "cd /data/local/tmp/syn && chmod 755 synfig && HOME=/data/local/tmp/syn LD_LIBRARY_PATH=. SYNFIG_MODULE_LIST=./synfig_modules.cfg ./synfig --version; HOME=/data/local/tmp/syn LD_LIBRARY_PATH=. SYNFIG_MODULE_LIST=./synfig_modules.cfg ./synfig walk.sifz -t png -o walk.png --time 1 -w 480 -h 270" 2>&1 | tee smoke/synfig-cli.txt | tail -20
  adb pull /data/local/tmp/syn/walk.png smoke/30-synfig-cli-walk.png >/dev/null 2>&1 || true
  # the picture must hold drawn shapes, not just the background colour
  # (with the layer modules missing synfig still writes a flat image)
  if [ -s smoke/30-synfig-cli-walk.png ] && python3 - <<'PY'
from PIL import Image
im = Image.open('smoke/30-synfig-cli-walk.png').convert('RGB')
cols = im.getcolors(1 << 20) or []
cols.sort(reverse=True)
other = sum(c for c, _ in cols[1:]) / (im.width * im.height)
print(f"synfig cli: {len(cols)} colours, {other:.1%} of pixels drawn")
raise SystemExit(0 if len(cols) > 8 and other > 0.02 else 1)
PY
  then echo "PASS: synfig command line rendered walk.sifz on Android" | tee -a smoke/results.txt
  else echo "FAIL: synfig command line drew nothing" | tee -a smoke/results.txt; fi
  if grep -q "Unable to find entrypoint" smoke/synfig-cli.txt; then echo "FAIL: synfig modules without an entry point: $(grep -o 'module "[^"]*"' smoke/synfig-cli.txt | tr '\n' ' ')" | tee -a smoke/results.txt; fi
fi

# ── غرفة سينفيغ: نواة synfig-core الأصلية ووحداتها ترسم مشهد walk.sifz، تشغّله، وتصدّره GIF ──
adb shell am force-stop $pkg; adb logcat -c
adb shell am start -n $main >/dev/null; sleep 15
adb shell am start -f 0x20000000 -n $main --es mersam.page SYNFIG >/dev/null; sleep 12
shot 20-synfig-room
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-synfig.xml 2>/dev/null
grep -q "ما انحملت" smoke/ui-synfig.xml && die "synfig libraries did not load"
grep -o 'سينفيغ جاهز[^"]*' smoke/ui-synfig.xml | head -1 | tee -a smoke/results.txt
grep -q "سينفيغ جاهز" smoke/ui-synfig.xml || die "synfig did not start (no ready line)"
tapText "مشي بسيط" || die "no walk sample in the Synfig room"
sleep 25; shot 21-synfig-walk
tapText "تشغيل" || die "no play button after opening walk.sifz"
sleep 3; shot 22-synfig-play-a
sleep 2; shot 23-synfig-play-b
tapText "إيقاف" || true
alive || die "the app closed while synfig played walk.sifz"
adb shell input swipe 540 1600 540 600 400; sleep 2
tapText "تصدير GIF" || die "no GIF export button"
# التصدير بالمحاكي (بدون معالج رسومي) ياخذ ~0.7 ث للإطار: ننتظر لحد 4 دقايق لحد ما يطلع «انحفظ»
for i in $(seq 1 24); do sleep 10; adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > smoke/ui-synfig2.xml 2>/dev/null; grep -q "انحفظ " smoke/ui-synfig2.xml && break; done
shot 24-synfig-export
grep -o 'انحفظ [^"]*' smoke/ui-synfig2.xml | head -1 | tee -a smoke/results.txt
adb logcat -d > smoke/logcat-synfig.txt
grep -E "ShakhbatSynfig" smoke/logcat-synfig.txt | tail -60 > smoke/synfig-log.txt
syncrash=$(grep -ciE "FATAL EXCEPTION|UnsatisfiedLinkError|signal 11|SIGSEGV|SIGABRT" smoke/logcat-synfig.txt)
echo "synfig crash lines: $syncrash" | tee -a smoke/results.txt
[ "$syncrash" -eq 0 ] || die "crash in the Synfig room"
grep -q "انحفظ " smoke/ui-synfig2.xml || die "synfig GIF export did not finish"
python3 - <<'PY' || die "synfig drew nothing or did not animate"
from PIL import Image
a=Image.open('smoke/22-synfig-play-a.png').convert('RGB'); b=Image.open('smoke/23-synfig-play-b.png').convert('RGB')
w,h=a.size; box=(0,int(h*0.2),w,int(h*0.6))
ca=a.crop(box); cb=b.crop(box)
ink=sum(1 for p in ca.getdata() if max(p)-min(p)>40 or sum(p)<300)
diff=sum(1 for p,q in zip(ca.getdata(),cb.getdata()) if abs(p[0]-q[0])+abs(p[1]-q[1])+abs(p[2]-q[2])>30)
print('synfig ink pixels',ink,'moving pixels',diff)
open('smoke/results.txt','a').write(f'synfig ink={ink} moving={diff}\n')
raise SystemExit(0 if ink>2000 and diff>50 else 1)
PY
echo "PASS: Synfig room rendered walk.sifz with synfig-core, played it and exported a GIF" | tee -a smoke/results.txt

# ── تشغيل طويل بسينفيغ: العين (مشهد ثقيل بتدرجات وتشويه) تشتغل 25 ثانية والتطبيق يبقى حي ويرد ──
adb logcat -c
adb shell am start -f 0x20000000 -n $main --es mersam.page SYNFIG >/dev/null; sleep 5
adb shell input swipe 540 600 540 1800 300; sleep 1; adb shell input swipe 540 600 540 1800 300; sleep 2
tapText "العين" || die "no eye sample in the Synfig room"
sleep 20; shot 25-synfig-eye
tapText "تشغيل" || die "no play button after opening eye.sifz"
for i in 1 2 3 4 5; do sleep 5; alive || die "the app closed while synfig played eye.sifz (${i}x5s)"; done
shot 26-synfig-eye-playing
tapText "إيقاف" || die "the studio did not answer while synfig played (no stop button)"
adb logcat -d > smoke/logcat-synfig-eye.txt
c=$(grep -ciE "FATAL EXCEPTION|signal 11|SIGSEGV|SIGABRT|ANR in" smoke/logcat-synfig-eye.txt)
echo "synfig eye crash/ANR lines: $c" | tee -a smoke/results.txt
[ "$c" -eq 0 ] || die "crash or ANR while synfig played eye.sifz"
echo "PASS: Synfig played eye.sifz for 25 s, app alive and answering" | tee -a smoke/results.txt
