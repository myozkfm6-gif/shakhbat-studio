#!/usr/bin/env python3
"""Safe cleanup (spec §20). Default is --dry-run. --apply deletes ONLY files that
 1) match the allowlist below, 2) are older than the rule's age, 3) are not open by any
    process, 4) match no protected pattern. Unknown files are never touched; no rm -rf.
Everything to be deleted is logged before, and the result after."""
import glob, os, subprocess, sys, time
D = "/opt/shakhbat"; LOG = f"{D}/logs/cleanup.log"
ALLOW = [  # (glob, min age days, why)
    ("/tmp/*.zip", 1, "تنزيلات مؤقتة مكتملة"),
    ("/tmp/tmp*", 2, "ملفات مؤقتة"),
    ("/tmp/*.gguf.part", 1, "تنزيل نموذج ناقص"),
    (f"{D}/tmp/**/*", 1, "ملفات شخبط المؤقتة"),
    (f"{D}/logs/*.log.[0-9]*", 30, "سجلات قديمة مدوّرة"),
    ("/root/.cache/pip/**/*", 7, "كاش pip"),
]
PROTECT = ["/models/", ".gguf", "mmproj", "tokenizer", "/kb/", "/backups/", "/projects/", "/training/",
           "checkpoint", "optimizer", "/eval", "events.jsonl", "api.key", "tg.token", "tg.chat", ".service"]

def open_files():
    s = set()
    for fd in glob.glob("/proc/[0-9]*/fd/*"):
        try: s.add(os.path.realpath(fd))
        except OSError: pass
    return s

def plan():
    now, opened, out = time.time(), open_files(), []
    for pat, days, why in ALLOW:
        for p in glob.glob(pat, recursive=True):
            if not os.path.isfile(p) or os.path.islink(p): continue
            rp = os.path.realpath(p)
            if any(x in rp for x in PROTECT): continue
            if now - os.path.getmtime(p) < days * 86400: continue
            if rp in opened: continue
            out.append((p, os.path.getsize(p), why))
    return out

def log(t):
    os.makedirs(os.path.dirname(LOG), exist_ok=True)
    with open(LOG, "a", encoding="utf-8") as f: f.write(time.strftime("%Y-%m-%d %H:%M ") + t + "\n")

apply = "--apply" in sys.argv
items = plan(); total = sum(s for _, s, _ in items)
print(f"{'تنظيف' if apply else 'تجربة (dry-run)'}: {len(items)} ملف، {total/1e6:.1f} MB")
for p, s, why in items[:200]: print(f"  {s/1e6:8.2f} MB  {why}  {p}")
if apply:
    log(f"قبل: {len(items)} ملف {total/1e6:.1f} MB")
    done = 0
    for p, s, _ in items:
        try: os.remove(p); done += s
        except OSError as e: log(f"تخطيت {p}: {e}")
    for pat in (f"{D}/tmp/**/",):  # only now-empty dirs under our tmp
        for d in sorted(glob.glob(pat, recursive=True), key=len, reverse=True):
            if d.rstrip("/") != f"{D}/tmp":
                try: os.rmdir(d)
                except OSError: pass
    subprocess.run("apt-get clean -qq", shell=True)
    subprocess.run("journalctl --vacuum-size=300M -q", shell=True, capture_output=True)
    free = subprocess.run("df -h / | awk 'NR==2{print $4}'", shell=True, capture_output=True, text=True).stdout.strip()
    log(f"بعد: انحذف {done/1e6:.1f} MB، فاضي الآن {free} (كاش apt وسجل النظام فوق 300MB نُظّفا)")
    print(f"انحذف {done/1e6:.1f} MB")
