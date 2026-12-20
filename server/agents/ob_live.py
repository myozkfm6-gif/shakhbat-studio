"""اختبار حي لوكيل محرك العظام على السيرفر: نموذج حقيقي + خادم OpenBone الحقيقي.
يطبع PASS/FAIL لكل طلب ويدز الصور والحركة وملف المشروع للتيليجرام (لصاحب البوت).
الاستخدام: python ob_live.py [--send]
"""
import asyncio
import base64
import json
import os
import sys
import tempfile
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
# نفس إعدادات خدمة الوكلاء (ترتيب المزودين، بدون أسرار)
_env = os.path.join(os.environ.get("SHAKHBAT_HOME", "/opt/shakhbat"), "agents.env")
if os.path.exists(_env):
    for line in open(_env, encoding="utf-8"):
        if "=" in line and not line.lstrip().startswith("#"):
            k, v = line.strip().split("=", 1)
            os.environ.setdefault(k, v)
from app.model_client import ModelClient  # noqa: E402
from app import openbone_agent as OA  # noqa: E402

PROMPTS = [
    "بمحرك العظام سويلي بطريق كيوت يلوّح بجناحه",
    "بمحرك العظام سويلي قطة برتقالية تهز ذيلها",
    "بمحرك العظام سويلي روبوت صغير يهز راسه",
]


async def main():
    send = "--send" in sys.argv
    client = ModelClient()
    print("providers:", [p["id"] + ":" + p["model"] for p in client.describe()], flush=True)
    tg = None
    if send:
        sys.path.insert(0, "/opt/shakhbat/ops")
        import tg  # noqa: F811
    ok = 0
    for msg in PROMPTS:
        t = time.time()
        try:
            r = await OA.run_openbone({"message": msg}, client)
        except Exception as e:  # noqa: BLE001
            print(f"FAIL {msg}: {type(e).__name__}: {str(e)[:200]}", flush=True); continue
        ins = r.get("inspect") or {}
        good = r.get("status") == "completed" and ins.get("ok") and r.get("preview_gif")
        ok += bool(good)
        print(f"{'PASS' if good else 'FAIL'} {msg} | {time.time() - t:.0f}s | bones={ins.get('bones')} slots={ins.get('slots')} "
              f"anims={ins.get('animations')} problems={ins.get('problems')} steps={[s.get('output') for s in r.get('steps', [])]} "
              f"providers={[s.get('provider') for s in r.get('steps', [])]}", flush=True)
        for m in r.get("meeting", []):
            print("   ", m["name_ar"], ":", m["text"][:200], flush=True)
        if send and r.get("status") == "completed":
            chat = tg.creds()[1]
            d = tempfile.mkdtemp()
            files = []
            for k, ext, kind in (("preview_png", "png", "photo"), ("rig_png", "png", "photo"), ("preview_gif", "gif", "animation")):
                if r.get(k):
                    p = f"{d}/{k}.{ext}"; open(p, "wb").write(base64.b64decode(r[k])); files.append((p, kind))
            p = f"{d}/project.obone"; open(p, "w", encoding="utf-8").write(r["obone"]); files.append((p, "document"))
            caps = {"photo": "🦴 " + msg, "animation": "🎞 الحركة من محرك OpenBone (نموذج حقيقي + أدوات المحرك الحقيقية)",
                    "document": "📦 ملف المشروع .obone: يفتح بغرفة العظام والمحرر بالتطبيق"}
            for i, (p, kind) in enumerate(files):
                cap = "🦴 ربط العظام" if p.endswith("rig_png.png") else caps[kind]
                tg.send_file(chat, p, kind, cap + (f"\n{ins.get('bones')} عظمة، {ins.get('slots')} جزء" if i == 0 else ""))
    print(f"SUMMARY {ok}/{len(PROMPTS)} passed", flush=True)

asyncio.run(main())
