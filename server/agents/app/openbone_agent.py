"""وكيل «محرك العظام» (OpenBone) لشخبط: يبني شخصية بالعظام ويحرّكها بأدوات خادم OpenBone الحقيقية (MCP).

المسار: الطلب ← نسوي مشروع جديد بمسار داخل مجلد العمل ← النموذج يرجّع خطوات أدوات (add_bone/add_slot/add_shape/
create_animation/set_keys/add_ik_constraint/add_physics_constraint …) ← ننفذها بالخادم الأصلي وحدة وحدة ونرجّع للنموذج
النتيجة والأخطاء ← يكمل أو يصلح (لحد 4 جولات) ← validate + get_stats ← render_frame (بالعظام وبدونها) + render_gif.
الناتج ملف .obone حقيقي ينفتح بغرفة العظام والمحرر الأصلي بالتطبيق وينعدل.

حماية: أدوات تقرا أو تكتب ملفات بمسار يحدده النموذج ممنوعة (فتح/استيراد/تصدير/حفظ بمسار)، والمسارات تنشال من الوسائط.
"""
from __future__ import annotations

import asyncio
import base64
import json
import re
import tempfile
import time
from pathlib import Path
from typing import Any, Callable

from app.model_client import ModelClient
from app.openbone_mcp import McpError, OpenBoneMcp, available
from app.protocol import extract_json

BLOCKED = {"new_project", "open_project", "import_skeleton", "import_image", "import_font", "import_audio", "export_file",
           "animate_from_video", "animate_from_pose_track", "process_image", "import_data", "retarget_animations",
           "save_project", "render_frame", "render_gif", "set_document", "get_document"}
PATH_KEYS = {"path", "out", "file", "src", "dir", "folder"}
CORE = ["add_bone", "update_bone", "add_slot", "add_shape", "update_attachment", "create_animation", "set_keys",
        "add_ik_constraint", "add_physics_constraint", "pose_bones", "update_slot", "delete_bone", "delete_slot", "undo"]

GUIDE = """نظام الإحداثيات (مهم):
- لوحة الرسم {W}×{H}. أصل الهيكل (عظمة الجذر root) عند x={OX}, y={OY} من فوق-يسار اللوحة.
- إحداثيات العظام محلية للأب، y لفوق (عكس الشاشة)، الزوايا بالدرجات عكس عقارب الساعة. rotation=90 يعني العظمة متجهة لفوق.
- العظمة الابن موضعها x على طول عظمة الأب: x=length الأب يعني بطرفه. مثلاً جسم طوله 80 لفوق، والراس ابنه بـ x=80.
- add_shape يرسم شكل متجهي على فتحة (slot)؛ x,y للشكل محلية للعظمة (x على طول العظمة). ellipse: width/height. polygon: points مسطحة [x0,y0,x1,y1,...].
- ترتيب الفتحات = ترتيب الرسم: الي تنضاف بعدين تنرسم فوق. ضيف الأذرع/الأرجل البعيدة أول، بعدين الجسم، بعدين الراس، بعدين الوجه والقريبة.
- set_keys للحركة: target "bone"، property rotation|x|y|scaleX|scaleY، keys [{time, value, curve:"linear"|"stepped"}]. قيم الدوران مطلقة نسبة للأب (نفس وحدة add_bone).
- للحركة المتكررة خلّي أول مفتاح وآخر مفتاح بنفس القيمة. استخدم curve الافتراضي (linear) أو أضف مفاتيح وسطية للنعومة.
- للشعر والذيل: سلسلة عظام + add_physics_constraint لكل وحدة (الأب أول). للرجلين: عظمتين + هدف + add_ik_constraint.
"""

SYSTEM = """أنت «فنان العظام» باستوديو شخبط. تبني شخصيات 2D بالعظام والأشكال المتجهية وتحرّكها بأدوات محرك OpenBone الحقيقي.
كل خطوة تنفذها أداة حقيقية بالمحرك، وترجعلك نتيجتها. ما ترسم صور: تبني عظام + فتحات + أشكال (ellipse/rect/polygon) بألوان وحدود.
ردك كائن JSON واحد بس:
{"say":"جملة قصيرة باللهجة العراقية","plan":["جزء1","جزء2"],"calls":[{"tool":"اسم الأداة","args":{...}}],"done":false}
- plan: أجزاء الشخصية ووين كل جزء (أول جولة بس).
- calls: لحد 60 خطوة بالجولة، تنفذ بالترتيب. استخدم أسماء (name) واضحة إنكليزية للعظام والفتحات وارجع إلها بالاسم.
- done=true لما الشخصية مكتملة والحركة المطلوبة موجودة (create_animation + set_keys). إذا طلب حركة، لازم تسوي حركة وحدة على الأقل.
- إذا رجعلك خطأ بخطوة، صلحها بالجولة الجاية (لا تعيد الخطوات الي نجحت).
- حدود سودة (stroke "#1b1b1b"، strokeWidth 3-5) وألوان مسطحة مبهجة. الشخصية بوسط اللوحة وتملي ثلثها تقريباً.
- ممنوع أدوات الملفات (فتح/استيراد/تصدير/حفظ)؛ المشروع مفتوح ومحفوظ تلقائياً، والرسم والتصدير علينا.

{GUIDE}
مخططات الأدوات الأساسية (JSON Schema مختصر):
{CORE}

كل الأدوات المتاحة (اسم: وصف):
{CATALOG}
"""

FIX = "نتائج خطواتك من المحرك (ok/خطأ). صلّح الفاشلة وكمّل الناقص، أو رجّع done=true إذا خلصت."


def _schema(t: dict) -> dict:
    s = dict(t.get("inputSchema") or {})
    s.pop("$schema", None)

    def strip(o):
        if isinstance(o, dict):
            return {k: strip(v) for k, v in o.items() if k not in ("pattern", "$schema", "additionalProperties", "propertyNames")}
        if isinstance(o, list):
            return [strip(x) for x in o]
        return o
    return strip(s)


def build_system(tools: list[dict], w: int, h: int, ox: float, oy: float) -> str:
    by = {t["name"]: t for t in tools}
    core = "\n".join(f"{n}: {json.dumps(_schema(by[n]), ensure_ascii=False, separators=(',', ':'))}" for n in CORE if n in by)
    sentence_end = re.compile(r"(?<=[.!])\s")
    cat = "\n".join(t["name"] + ": " + sentence_end.split((t.get("description") or "").strip())[0][:140]
                    for t in tools if t["name"] not in BLOCKED)
    return (SYSTEM.replace("{GUIDE}", GUIDE.replace("{W}", str(w)).replace("{H}", str(h)).replace("{OX}", str(int(ox))).replace("{OY}", str(int(oy))))
            .replace("{CORE}", core).replace("{CATALOG}", cat))


def _clean(args: Any) -> dict:
    if not isinstance(args, dict):
        return {}
    return {k: v for k, v in args.items() if k not in PATH_KEYS}


def _json(raw: str) -> dict:
    s = extract_json(raw)
    if not s:
        raise ValueError("ما بيه JSON")
    return json.loads(s)


def run_calls(m: OpenBoneMcp, calls: list, limit: int = 60) -> list[dict]:
    out = []
    for c in (calls or [])[:limit]:
        if not isinstance(c, dict):
            continue
        name = str(c.get("tool") or c.get("name") or "")
        if name in BLOCKED or not name:
            out.append({"tool": name, "ok": False, "error": "أداة ممنوعة هنا"})
            continue
        try:
            r = m.call(name, _clean(c.get("args")))
            err = None if r["ok"] else (r["data"].get("error") if isinstance(r["data"], dict) else r["text"])[:300]
            out.append({"tool": name, "ok": r["ok"], **({"error": err} if err else {}),
                        **({"id": r["data"].get("id")} if r["ok"] and isinstance(r["data"], dict) and r["data"].get("id") else {})})
        except McpError as e:
            out.append({"tool": name, "ok": False, "error": str(e)[:300]})
    return out


def inspect(m: OpenBoneMcp) -> dict:
    """فحص حقيقي من المحرك: validate + get_stats + الحركات وعدد مفاتيحها."""
    v = m.call("validate", {}).get("data") or {}
    st = m.call("get_stats", {}).get("data") or {}
    doc = json.loads(Path(m.workdir, "project.obone").read_text(encoding="utf-8"))
    anims = [{"name": a.get("name"), "timelines": len(a.get("timelines") or [])} for a in doc.get("animations") or []]
    issues = v.get("issues") if isinstance(v, dict) else None
    visible = st.get("attachments", {}).get("visible") if isinstance(st.get("attachments"), dict) else st.get("visibleAttachments")
    bones = st.get("bones") or len(doc.get("skeleton", {}).get("bones") or [])
    slots = st.get("slots") or len(doc.get("skeleton", {}).get("slots") or [])
    probs = []
    if bones < 3: probs.append("الهيكل بيه أقل من 3 عظام")
    if slots < 3: probs.append("أقل من 3 أجزاء مرسومة (فتحات)")
    if issues: probs += [str(i.get("message") or i)[:120] for i in issues[:4]]
    return {"bones": bones, "slots": slots, "visible": visible, "animations": anims, "validate": issues or [], "problems": probs,
            "ok": not probs}


async def run_openbone(payload: dict, client: ModelClient, emit: Callable[[dict], None] | None = None) -> dict:
    emit = emit or (lambda e: None)
    t0 = time.monotonic()
    msg = str(payload.get("message", "")).strip()
    if not available():
        return {"kind": "openbone", "status": "failed", "reply": "محرك العظام (OpenBone) مو منصّب على السيرفر بعد."}
    w, h = int(payload.get("width") or 600), int(payload.get("height") or 600)
    bg = str(payload.get("background") or "#FFE2B8")
    want_anim = bool(re.search(r"حرك|تحريك|يمشي|يركض|يرقص|يلوح|يقفز|ينط|يطير|يتنفس|يرمش|يهز|يلف|حركة|animate|walk|wave|dance|jump", msg, re.I)) or bool(payload.get("animate", True))
    work = Path(tempfile.mkdtemp(prefix="obone-"))
    steps, meeting = [], []
    emit({"type": "plan", "agents": ["bone_artist", "bone_inspector"], "kind": "openbone"})

    def session():
        m = OpenBoneMcp(work)
        r = m.call("new_project", {"name": (msg[:40] or "shakhbat"), "path": "project.obone", "width": w, "height": h,
                                   "originX": w / 2, "originY": h * 0.8, "background": bg})
        if not r["ok"]:
            raise McpError(r["text"][:200])
        return m

    m = await asyncio.to_thread(session)
    try:
        tools = await asyncio.to_thread(m.tools)
        system = build_system(tools, w, h, w / 2, h * 0.8)
        user = f"الطلب: {msg}\n" + ("لازم حركة وحدة متكررة على الأقل (create_animation + set_keys)، مدتها 1-2 ثانية." if want_anim else "")
        msgs = [{"role": "user", "content": user}]
        o: dict = {}
        report: dict = {}
        total_ok = 0
        for rnd in range(4):
            ta = time.monotonic()
            emit({"type": "agent_start", "agent": "bone_artist", "attempt": rnd})
            raw, prov = await client.complete("bone_artist", system, msgs, 6000, 0.3)
            try:
                o = _json(raw)
            except (ValueError, json.JSONDecodeError) as e:
                steps.append({"agent": "bone_artist", "ok": False, "error": str(e)[:120], "provider": prov})
                msgs += [{"role": "assistant", "content": raw[:1200]}, {"role": "user", "content": "ردك ما انقرى. رجّع كائن JSON واحد بس."}]
                continue
            results = await asyncio.to_thread(run_calls, m, o.get("calls") or [])
            good = sum(1 for r in results if r["ok"])
            total_ok += good
            steps.append({"agent": "bone_artist", "ok": True, "provider": prov, "ms": int((time.monotonic() - ta) * 1000),
                          "output": {"calls": len(results), "ok": good, "failed": len(results) - good}})
            say = str(o.get("say") or "")[:300]
            line = {"agent": "bone_artist", "name_ar": "فنان العظام", "text": f"{say} ({good}/{len(results)} خطوة نجحت)".strip()}
            meeting.append(line)
            emit({"type": "agent_done", "agent": "bone_artist", "ok": True, "chat": line["text"]})
            report = await asyncio.to_thread(inspect, m)
            if want_anim and not any(a["timelines"] for a in report["animations"]):
                report["problems"].append("ماكو حركة بمفاتيح بعد")
                report["ok"] = False
            ins = {"agent": "bone_inspector", "name_ar": "مفتش العظام",
                   "text": f"{report['bones']} عظمة، {report['slots']} جزء، {len(report['animations'])} حركة. " +
                           ("تمام 👍" if report["ok"] else "ناقص: " + "؛ ".join(report["problems"][:3]))}
            meeting.append(ins)
            emit({"type": "agent_done", "agent": "bone_inspector", "ok": True, "chat": ins["text"]})
            failed = [r for r in results if not r["ok"] and r.get("error") != "أداة ممنوعة هنا"]
            if report["ok"] and o.get("done") and not failed:
                break
            # the model sent nothing new and the inspector is happy: the work is done
            if report["ok"] and not results and rnd >= 1:
                break
            if report["ok"] and o.get("done") and len(failed) <= 2 and rnd >= 1:
                break
            msgs += [{"role": "assistant", "content": json.dumps({"say": say, "calls": f"[{len(results)} خطوة]", "done": o.get("done")}, ensure_ascii=False)},
                     {"role": "user", "content": FIX + "\n" + json.dumps({"results": results[-60:], "inspector": report["problems"]}, ensure_ascii=False)[:6000]}]
        if total_ok == 0:
            return {"kind": "openbone", "status": "failed", "reply": "ما كدرت أبني الشخصية، النموذج ما رجّع خطوات صالحة.", "steps": steps, "meeting": meeting}
        anim = next((a["name"] for a in report.get("animations", []) if a["timelines"]), None)

        def renders():
            png = m.call("render_frame", {"showBones": False, "showBoundingBoxes": False})
            rig = m.call("render_frame", {"showBones": True, "showBoundingBoxes": False})
            gif = m.call("render_gif", {"animation": anim, "duration": 2, "fps": 20, "scale": 0.6, "out": "anim.gif"}) if anim else None
            return png, rig, gif
        png, rig, gif = await asyncio.to_thread(renders)
        img = lambda r: base64.b64encode(r["images"][0][1]).decode() if r and r.get("images") else None
        doc_text = (work / "project.obone").read_text(encoding="utf-8")
        return {"kind": "openbone", "status": "completed", "reply": str(o.get("say") or "خلصت الشخصية."), "plan": o.get("plan"),
                "obone": doc_text, "inspect": report, "animation": anim,
                "preview_png": img(png), "rig_png": img(rig), "preview_gif": img(gif),
                "steps": steps, "meeting": meeting, "selected_agents": ["bone_artist", "bone_inspector"],
                "ms": int((time.monotonic() - t0) * 1000)}
    finally:
        await asyncio.to_thread(m.close)
