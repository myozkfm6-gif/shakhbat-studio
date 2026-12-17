#!/usr/bin/env python3
"""اختبار حي بنموذج حقيقي (مو Mock): كل وكيل لوحده (13) + سيناريوهات التعاون (1-5).
السيناريو 6 (رسم فعلي داخل محرك التطبيق) ينفحص على المحاكي (.github/workflows) لأن المحرك بالتطبيق.
الاستخدام: python live_test.py [--providers bunduq,kilo] [--out report.json] [--only agents|scenarios]
يطبع جدول PASS/FAIL ويكتب JSON بكل المدخلات والمخرجات والزمن. ما يطبع مفاتيح.
"""
from __future__ import annotations

import argparse
import asyncio
import json
import os
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

ap = argparse.ArgumentParser()
ap.add_argument("--providers", default=os.environ.get("AGENT_PROVIDERS", "bunduq,kilo"))
ap.add_argument("--out", default="live_report.json")
ap.add_argument("--only", default="")
args = ap.parse_args()
os.environ["AGENT_PROVIDERS"] = args.providers

from app import protocol, tools  # noqa: E402
from app.agents import AGENTS, run_agent  # noqa: E402
from app.graph import run_checks, run_workflow  # noqa: E402
from app.model_client import ModelClient  # noqa: E402

BIBLE = {"name": "زرزور", "face": "مدور", "eyes": "كبيرة سودة", "colors": {"skin": "#F2C28B", "shirt": "#3A7BD5", "hair": "#3B2416"},
         "outfit": "قميص أزرق", "proportions": "3 رؤوس", "body": "قصير ومدور", "parts": ["body", "head", "eyes", "mouth", "arm_r", "arm_l", "leg_r", "leg_l"],
         "must_keep": ["القميص الأزرق", "الشعر البني"]}
BAD_DRAWING = {"say": "رسمت", "actions": [{"t": "part", "name": "char"}, {"t": "fill_ellipse", "cx": 500, "cy": 500, "rx": 40, "ry": 40, "color": "#FF0000"}]}


def has(o, *keys):
    return isinstance(o, dict) and all(k in o and o[k] not in (None, "", [], {}) for k in keys)


# (وكيل، مدخلات الحالة، النتيجة المتوقعة نصاً، دالة التحقق)
CASES = [
    ("planner", {"message": "ارسملي شخصية كرتونية كاملة وخليها قابلة للتحريك"}, {}, "خطة بمراحل ووكلاء معروفين",
     lambda o, st: has(o, "goal", "steps", "agents") and all(a in AGENTS for a in o["agents"] if isinstance(a, str))),
    ("art_director", {"message": "قطة كرتونية بالليل"}, {}, "أسلوب + لوحة ألوان hex + خط + تكوين",
     lambda o, st: has(o, "style", "palette", "line", "composition") and any("#" in json.dumps(c) for c in o["palette"])),
    ("drawing", {"message": "ارسم تفاحة حمراء بورقة خضراء", "mode": "studio"}, {"kind": "draw"}, "أوامر رسم صالحة للمحرك، أكثر من جزء",
     lambda o, st: bool(o.get("actions")) and st["report"]["ok"] and len(st["report"]["stats"]["parts"]) >= 2),
    ("character_bible", {"message": "شخصية جديدة: ولد اسمه زرزور لابس قميص أزرق وشعره بني"}, {"kind": "character"}, "هوية كاملة بألوان hex وmust_keep ثم استرجاعها",
     lambda o, st: has(o, "name", "colors", "must_keep") and all(str(v).startswith("#") for v in o["colors"].values())),
    ("animator", {"message": "خلي الكرة تنط على الأرض"}, {}, "خطة fbf بإطارات 2..8 وتوقيت",
     lambda o, st: has(o, "method", "fps", "frames") and o["method"] in ("fbf", "bones") and 2 <= len(o["frames"]) <= 8),
    ("storyboard", {"message": "قطة تطارد فراشة بالحديقة وتطيح بالماي"}, {}, "2..6 لقطات بكاميرا ومدة",
     lambda o, st: has(o, "shots") and 2 <= len(o["shots"]) <= 6 and all(isinstance(s, dict) and s.get("camera") for s in o["shots"])),
    ("background", {"message": "غرفة نوم طفل بالليل"}, {}, "عناصر بصناديق داخل 0..1000 وخط أفق",
     lambda o, st: has(o, "setting", "elements") and all(isinstance(e, dict) and len(e.get("box", [])) == 4 for e in o["elements"])),
    ("dialogue", {"message": "حوار قصير بالعراقي بين بندق ولوز عن الكيك"}, {}, "أسطر بمتحدث ونص",
     lambda o, st: has(o, "lines") and all(isinstance(l, dict) and l.get("speaker") and l.get("text") for l in o["lines"])),
    ("critic", {"message": "ارسم شخصية زرزور كاملة"}, {"drawing": True}, "يكتشف إن الرسمة ناقصة/صغيرة ويطلب fix",
     lambda o, st: has(o, "verdict") and o["verdict"] == "fix" and bool(o.get("issues"))),
    ("researcher", {"message": "شلون ارسم عيون كرتونية معبرة؟"}, {}, "جواب من الكتب بمصادر موجودة فعلاً، والاستنتاج منفصل",
     lambda o, st: has(o, "answer") and all(str(f.get("book")) in {str(h.get("book")) for h in (st.get("kb_hits") or [])} for f in (o.get("facts") or []) if isinstance(f, dict))),
    ("production", {"message": "حلقة قصيرة 30 ثانية: بندق يطبخ"}, {}, "مراحل + تصدير بصيغة موجودة بالمحرك",
     lambda o, st: has(o, "stages", "export") and any(f.lower() in json.dumps(o["export"], ensure_ascii=False).lower() for f in tools.ENGINE["export"])),
    ("code_engineer", {"message": "التطبيق ينهار من أفتح المعرض",
                       "project_context": {"code": "java.lang.NullPointerException: Attempt to invoke virtual method 'int java.util.List.size()' on a null object reference\n at com.shakhbat.gallery.GalleryScreen.load(GalleryScreen.kt:88)"}},
     {}, "تشخيص + سبب + إصلاح + اختبارات (اقتراح بس)", lambda o, st: has(o, "diagnosis", "root_cause", "fix", "tests")),
    ("qa", {"message": "تحقق من مخرجات الفريق"}, {"qa": True}, "تقرير يطابق الفحوص الآلية (فيها فشل مقصود)",
     lambda o, st: has(o, "report") and o.get("passed") is False),
]


async def one(client, agent, payload, extra, expect, ok_fn):
    st = {"payload": {"source": "test", **payload}, "outputs": {}, "steps": [], "kind": extra.get("kind", "draw"), "dialect": "العراقية"}
    if extra.get("drawing"):
        c = protocol.check(BAD_DRAWING)
        st["outputs"]["drawing"] = c.to_json(); st["outputs"]["character_bible"] = BIBLE
        st["drawing_report"] = {"ok": False, "stats": c.stats(), "problems": protocol.structure_problems(c, "character")}
    if extra.get("qa"):
        st["outputs"] = {"character_bible": {**BIBLE, "colors": {"skin": "orange"}}, "storyboard": {"shots": [{"n": 1}]}}
        st["steps"] = [{"agent": "character_bible", "ok": True}, {"agent": "storyboard", "ok": True}]
        st["checks"] = run_checks(st)
    t0 = time.monotonic()
    try:
        step = await run_agent(AGENTS[agent], st, client)
    except Exception as e:  # noqa: BLE001
        return {"agent": agent, "input": payload, "expected": expect, "status": "FAIL", "error": str(e)[:300], "ms": int((time.monotonic() - t0) * 1000)}
    o = step.get("output")
    st2 = {**st, "report": step.get("report") or {}}
    passed = bool(step.get("ok")) and bool(ok_fn(o or {}, st2))
    extra_note = ""
    if agent == "character_bible" and passed:
        doc = tools.CharacterStore().put(o)
        back = tools.CharacterStore().get(o["name"])
        passed = back is not None and back["colors"] == o["colors"]
        extra_note = f"انحفظ واسترجع (نسخة {doc['version']})"
    return {"agent": agent, "input": payload, "expected": expect, "status": "PASS" if passed else "FAIL", "ms": step.get("ms"),
            "provider": step.get("provider"), "actual": o, "report": step.get("report"), "error": step.get("error"), "note": extra_note,
            "kb_hits": len(st.get("kb_hits") or []) if agent == "researcher" else None}


SCENARIOS = [
    ("1 إنشاء شخصية", {"message": "ارسملي شخصية كرتونية جديدة: بنية اسمها نونو لابسة فستان أصفر", "task_type": "auto"},
     {"planner", "art_director", "character_bible", "drawing", "critic"}, lambda r: bool(r["drawing"]) and r["drawing_report"]["ok"] and len(r["drawing_report"]["stats"]["parts"]) >= 6),
    ("2 تحريك شخصية", {"message": "حرّك شخصية نونو وهي تلوّح بإيدها، 4 إطارات", "mode": "animate"},
     {"planner", "character_bible", "animator", "drawing", "qa"}, lambda r: bool(r["drawing"]) and r["drawing_report"]["stats"]["frames"] >= 1),
    ("3 مشهد كامل", {"message": "ارسم مشهد كامل: شارع بغدادي وقت الغروب ويا بيوت وشجرة نخل"},
     {"storyboard", "background", "art_director", "drawing", "critic"}, lambda r: bool(r["drawing"]) and len(r["drawing_report"]["stats"]["parts"]) >= 5),
    ("4 إصلاح مشكلة تقنية", {"message": "التطبيق يطفي من أفتح المعرض، هذا سجل الخطأ",
                             "project_context": {"code": "java.lang.IllegalStateException: LayoutNode should be attached to an owner\n at androidx.compose.ui.node.LayoutNode.requireOwner\n at com.shakhbat.gallery.GalleryScreen"}},
     {"researcher", "code_engineer", "qa"}, lambda r: bool((r["outputs"].get("code_engineer") or {}).get("fix"))),
    ("5 طلب عراقي", {"message": "هلا شخبط، أريدك تسويلي رسمة بزونة نايمة على الكنبة، بس خليها كيوت هواية"},
     {"art_director", "drawing"}, lambda r: r["dialect"] == "العراقية" and bool(r["drawing"]) and any("\u0600" <= ch <= "\u06FF" for ch in r["reply"])),
]


import logging
logging.basicConfig(level=logging.INFO, format="%(levelname).1s %(message)s")
for _n in ("httpx", "httpcore"): logging.getLogger(_n).setLevel(logging.WARNING)


async def main():
    client = ModelClient()
    print("providers:", [p["id"] + ":" + p["model"] for p in client.describe()], flush=True)
    rep = {"providers": client.describe(), "agents": [], "scenarios": [], "started": int(time.time())}
    if args.only in ("", "agents"):
        for case in CASES:
            r = await one(client, *case)
            rep["agents"].append(r)
            print(f"{r['status']:5} {r['agent']:16} {r.get('ms') or 0:>7} ms  {r.get('provider') or '-':8} {r.get('error') or r.get('note') or ''}"[:200], flush=True)
    if args.only in ("", "scenarios"):
        for name, payload, must, ok_fn in SCENARIOS:
            t0 = time.monotonic()
            try:
                r = await run_workflow({"source": "test", **payload}, client)
                sel = set(r["selected_agents"])
                ok = must <= sel and r["status"] in ("completed", "partial") and ok_fn(r)
                row = {"scenario": name, "input": payload["message"], "status": "PASS" if ok else "FAIL", "ms": r["ms"], "kind": r["kind"],
                       "agents": r["selected_agents"], "missing_agents": sorted(must - sel), "steps": [(s["agent"], s.get("ok"), s.get("ms"), s.get("provider"), s.get("error")) for s in r["steps"]],
                       "drawing_report": r["drawing_report"], "reply": r["reply"][:1500], "checks": r["checks"], "character_saved": r["character_saved"],
                       "drawing": r["drawing"], "meeting": (r.get("meeting") or [])[:12]}
            except Exception as e:  # noqa: BLE001
                row = {"scenario": name, "status": "FAIL", "error": str(e)[:300], "ms": int((time.monotonic() - t0) * 1000)}
            if "drawing" in row:
                for m in row.get("meeting", []):
                    print(f"   💬 {m.get('name_ar')}: {str(m.get('text'))[:160]}", flush=True)
                d = row.get("drawing") or {}
                if d.get("actions"):
                    try:   # محرك رسم البوت على نفس الأوامر
                        from app import render
                        res = render.render(d["actions"])
                        base = os.path.join(os.path.dirname(os.path.abspath(args.out)), "render-" + name)
                        row["render"] = {"files": render.save(res, base), "layers": res["layers"], "frames": len(res["frames"])}
                        print(f"   🎨 render ok: {len(res['layers'])} layers, {len(res['frames'])} frames -> {base}.png", flush=True)
                    except Exception as e:  # noqa: BLE001
                        row["render"] = {"error": str(e)[:200]}
                        print(f"   🎨 render FAIL {e}", flush=True)
            rep["scenarios"].append(row)
            print(f"{row['status']:5} {name:22} {row.get('ms', 0):>7} ms  {' → '.join(row.get('agents', []))} {row.get('missing_agents') or ''} {row.get('error') or ''}"[:300], flush=True)
    rep["usage"] = {"agents": {k: v.as_dict() for k, v in client.usage.items()}, "providers": {k: v.as_dict() for k, v in client.provider_usage.items()}}
    await client.close()
    json.dump(rep, open(args.out, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    allr = rep["agents"] + rep["scenarios"]
    print(f"SUMMARY pass={sum(r['status'] == 'PASS' for r in allr)} fail={sum(r['status'] != 'PASS' for r in allr)} -> {args.out}")


asyncio.run(main())
