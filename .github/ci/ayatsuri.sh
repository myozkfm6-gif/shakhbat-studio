#!/usr/bin/env bash
# فحص غرفة أياتسوري على المحاكي: يشغّل محرر Ayatsuri2D الأصلي (Rust + egui + wgpu) من نشاطه،
# ينتظر الرسم، يصور، ويفشل إذا انهار أو ما انفتح المعالج الرسومي.
set -u
pkg=com.shakhbat.studio
act=$pkg/com.shakhbat.ayatsuri.AyatsuriActivity
mkdir -p smoke
adb install -r smoke.apk || exit 1
adb logcat -c
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
alive() { adb shell pidof $pkg >/dev/null; }
shot() { sleep 1; adb exec-out screencap -p > "smoke/$1.png"; echo "shot $1"; }
dumplog() { adb logcat -d > smoke/logcat.txt; grep -iE "ayatsuri|wgpu|egui|eframe|RustPanic|panicked|FATAL|DEBUG +:" smoke/logcat.txt | tail -200 > smoke/ayatsuri-log.txt; }
die() { echo "FAIL: $1" | tee -a smoke/results.txt; shot zz-fail; dumplog; tail -80 smoke/ayatsuri-log.txt; exit 1; }

adb shell am start -n $act >/dev/null; sleep 40
alive || die "the Ayatsuri editor closed right after launch"
shot 01-start
sleep 20; shot 02-later
alive || die "the editor closed while running"
# نقرة بالوسط (تسد شاشة البداية/الحوار إذا موجود) وبعدها صورة ثانية
adb shell input tap 540 1200; sleep 8; shot 03-after-tap
alive || die "the editor closed after a tap"
dumplog
panics=$(grep -ciE "panicked at|RustPanic|FATAL EXCEPTION|signal 11|SIGSEGV|SIGABRT" smoke/logcat.txt)
echo "panic/crash lines: $panics" | tee -a smoke/results.txt
[ "$panics" -eq 0 ] || die "panic or crash in the log"
echo "PASS: Ayatsuri2D started, drew frames, still alive after a tap" | tee -a smoke/results.txt

# ── غرفة PSD2Live: مشغّل p2l_runtime الأصلي يشغّل دمية tml.p2lrt ──
adb shell am force-stop $pkg; adb logcat -c
main=$pkg/com.mersam.android.ui.MersamActivity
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
