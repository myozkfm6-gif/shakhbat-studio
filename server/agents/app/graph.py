"""منظومة الفريق (LangGraph): مشرف → مراحل وكلاء (توازي محدود داخل المرحلة) → نتيجة.
المشرف يعدّل الخطة أثناء التنفيذ: يضيف وكلاء طلبهم المخطط، ويرجّع الرسام مرة وحدة إذا الفحص الآلي أو الناقد لكوا مشكلة جوهرية.
"""
from __future__ import annotations

import asyncio
import re
import time
from typing import Any, Callable, TypedDict

from langchain_core.runnables import RunnableConfig
from langgraph.graph import END, StateGraph

from app import memory as pmem, studio, supervisor, tools
from app.agents import AGENTS, run_agent
from app.config import settings
from app.model_client import ModelClient

HEX = re.compile(r"^#?[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")


class State(TypedDict, total=False):
    payload: dict
    kind: str
    dialect: str
    stages: list
    idx: int
    steps: list
    outputs: dict
    stored_characters: list
    kb_hits: Any
    checks: list
    drawing_report: dict
    result_text: str
    fixes_left: int
    continues_left: int
    continue_draw: dict
    executed: int
    character_saved: dict
    status: str
    meeting: list
    memory_brief: str
    style_brief: str
    continuity: dict


def _emit(config: RunnableConfig) -> Callable[[dict], None]:
    return (config.get("configurable") or {}).get("emit") or (lambda e: None)


def _client(config: RunnableConfig) -> ModelClient:
    return config["configurable"]["client"]


async def node_supervisor(st: State, config: RunnableConfig) -> State:
    p = st["payload"]
    kind = supervisor.classify(str(p.get("message", "")), str(p.get("task_type", "auto")))
    explicit = [a for a in (p.get("agents") or []) if a in AGENTS] or None
    stages = supervisor.team(kind, explicit)
    store = tools.CharacterStore()
    stored = store.find_in(str(p.get("message", "")))
    cb = p.get("character_bible") or {}
    if isinstance(cb, dict) and cb.get("name") and not any(s.get("name") == cb["name"] for s in stored):
        stored.append(cb)
    # ماكو داعي لحارس الشخصيات إذا الطلب رسم بسيط وما بيه شخصية مخزونة
    if kind == "animation" and not stored and not re.search(r"(شخصية|شخصيه|كاركتر)", str(p.get("message", ""))):
        stages = [s for s in stages if s != ["character_bible"]]
    if not explicit:
        stages = supervisor.helpers(kind, str(p.get("message", "")), stages, settings.max_agent_steps)
    # ذاكرة المشروع ودليل الأسلوب (قراءة بس)
    pid = str(p.get("project_id") or "").strip()
    mem_brief, style_id = "", p.get("style")
    if pid:
        try:
            mem = pmem.ProjectMemory(); mem_brief = mem.brief(pid); style_id = style_id or mem.get(pid).get("style")
        except (ValueError, OSError):
            mem_brief = ""
    style_brief = studio.style_brief(style_id) if style_id else ""
    dia = supervisor.dialect(str(p.get("message", "")))
    _emit(config)({"type": "plan", "kind": kind, "dialect": dia, "stages": stages, "stored_characters": [s.get("name") for s in stored]})
    # غرفة الاجتماعات: المشرف يفتح الجلسة ويوزع الشغل (جملة ثابتة بدون نموذج)
    who = " و".join(AGENTS[a].ar for a in stages[0]) if stages else ""
    opening = {"agent": "supervisor", "name_ar": "المشرف",
               "text": f"هلا شباب، عدنا طلب جديد: «{str(p.get('message', ''))[:90]}». " + (f"نبدي بـ{who}، وكل واحد يحجي رأيه للي بعده." if who else "")}
    _emit(config)({"type": "chat", **opening})
    return {"kind": kind, "dialect": dia, "stages": stages, "idx": 0, "steps": [], "outputs": {}, "stored_characters": stored,
            "fixes_left": 1, "continues_left": 3, "executed": 0, "status": "running", "meeting": [opening],
            "memory_brief": mem_brief, "style_brief": style_brief}


def run_checks(st: dict) -> list[dict]:
    """فحوص آلية حقيقية لمخرجات الفريق (بدون نموذج). الـQA يكتب تقريره منها وما يكدر يغير نتيجتها."""
    out = st.get("outputs", {}); checks = []
    def add(name, ok, detail=""): checks.append({"name": name, "ok": bool(ok), "detail": detail})
    for s in st.get("steps", []):
        if s["agent"] != "qa":
            add(f"{s['agent']}: مخرج مقروء", s.get("ok"), s.get("error", ""))
    if "drawing" in out:
        r = st.get("drawing_report") or {}
        add("أوامر الرسم صالحة للمحرك", r.get("ok"), "; ".join(r.get("problems", [])[:3]))
        add("بيها أفعال رسم", (r.get("stats") or {}).get("acts", 0) > 0)
    cb = out.get("character_bible")
    if isinstance(cb, dict):
        cols = cb.get("colors") if isinstance(cb.get("colors"), dict) else {}
        add("ألوان الشخصية أكواد hex", cols and all(isinstance(v, str) and HEX.match(v) for v in cols.values()), str(cols)[:120])
        add("ملف الشخصية بيه must_keep", bool(cb.get("must_keep")))
    an = out.get("animator")
    if isinstance(an, dict):
        fr = an.get("frames") or []
        add("التحريك: عدد الإطارات 2..8", isinstance(fr, list) and 2 <= len(fr) <= 8, f"{len(fr) if isinstance(fr, list) else '?'}")
        add("التحريك: طريقة مدعومة", an.get("method") in ("fbf", "bones"), str(an.get("method")))
        bm = an.get("bone_motions") or []
        add("التحريك: حركات عظام موجودة بالمحرك", all(m in tools.ENGINE["bone_motions"] for m in bm) if isinstance(bm, list) else False, str(bm)[:80])
        if "drawing" in out and an.get("method") == "fbf":
            add("الرسام سوّى إطارات", ((st.get("drawing_report") or {}).get("stats") or {}).get("frames", 0) >= 1)
    sb = out.get("storyboard")
    if isinstance(sb, dict):
        sh = sb.get("shots") or []
        add("الستوري بورد: 2..6 لقطات", isinstance(sh, list) and 2 <= len(sh) <= 6, str(len(sh) if isinstance(sh, list) else "?"))
    bg = out.get("background")
    if isinstance(bg, dict):
        el = bg.get("elements") or []
        ok = isinstance(el, list) and el and all(isinstance(e, dict) and isinstance(e.get("box"), list) and len(e["box"]) == 4 and all(isinstance(v, (int, float)) and 0 <= v <= 1000 for v in e["box"]) for e in el)
        add("الخلفية: عناصر بصناديق داخل اللوحة", ok)
    dl = out.get("dialogue")
    if isinstance(dl, dict):
        add("الحوار: أسطر بمتحدث ونص", isinstance(dl.get("lines"), list) and all(isinstance(l, dict) and l.get("speaker") and l.get("text") for l in dl["lines"]) and dl["lines"])
    rs = out.get("researcher")
    if isinstance(rs, dict):
        books = {str(h.get("book")) for h in (st.get("kb_hits") or [])}
        facts = rs.get("facts") or []
        cited = [f for f in facts if isinstance(f, dict)]
        add("الباحث: كل معلومة من الكتب لها مصدر موجود فعلاً بالنتائج", all(str(f.get("book")) in books for f in cited) if cited else not books,
            f"facts={len(cited)} kb_hits={len(st.get('kb_hits') or [])}")
    cont = st.get("continuity")
    if isinstance(cont, dict):
        add("الاستمرارية بين الإطارات", cont.get("ok"), "؛ ".join(i["ar"] for i in cont.get("issues", [])[:3]))
    cam = out.get("camera_director")
    if isinstance(cam, dict):
        ks = [k for sh in (cam.get("shots") or []) if isinstance(sh, dict) for k in (sh.get("keys") or [])]
        ok = bool(ks) and all(isinstance(k, dict) and 0 <= float(k.get("at", 0)) <= 1 and 0.5 <= float(k.get("zoom", 1)) <= 4 for k in ks)
        add("الكاميرا: مفاتيح صالحة (at 0..1، zoom 0.5..4)", ok, f"{len(ks)} مفتاح")
    sbd = out.get("scene_breakdown")
    if isinstance(sbd, dict):
        shots = [sh for sc in (sbd.get("scenes") or []) if isinstance(sc, dict) for sh in (sc.get("shots") or []) if isinstance(sh, dict)]
        add("تقطيع المشاهد: لقطات بشخصيات وخلفية ومدة", bool(shots) and all(sh.get("background") and sh.get("duration_s") for sh in shots), f"{len(shots)} لقطة")
    cd = out.get("comedy_director")
    if isinstance(cd, dict):
        add("الكوميديا: beats ومؤثرات صوتية", bool(cd.get("beats")) and bool(cd.get("sfx")))
    ce = out.get("code_engineer")
    if isinstance(ce, dict):
        add("مهندس الكود: إصلاح واختبارات مقترحة", bool(ce.get("fix")) and bool(ce.get("tests")))
    pr = out.get("production")
    if isinstance(pr, dict):
        fmt = str((pr.get("export") or {}).get("format", "")) if isinstance(pr.get("export"), dict) else str(pr.get("export"))
        add("الإنتاج: صيغة تصدير موجودة بالمحرك", any(f.lower() in fmt.lower() for f in tools.ENGINE["export"]), fmt[:60])
    return checks


async def node_stage(st: State, config: RunnableConfig) -> State:
    emit = _emit(config); client = _client(config)
    stages = [list(s) for s in st["stages"]]; idx = st["idx"]
    group = stages[idx]
    if st["executed"] + len(group) > settings.max_agent_steps:
        emit({"type": "limit", "message": "وصلنا حد خطوات الوكلاء"})
        return {"idx": len(stages), "status": "partial"}
    st = dict(st); st["outputs"] = dict(st["outputs"]); st["steps"] = list(st["steps"])
    if "qa" in group:
        st["checks"] = run_checks(st)
    # فحص الناقد للرسم البسيط: إذا الفحص الآلي نظيف ماكو داعي لطلب نموذج (يتسجل خطوة قواعد بس)
    if group == ["critic"] and st["kind"] == "draw" and st.get("drawing_report", {}).get("ok") and not st.get("drawing_report", {}).get("problems"):
        step = {"agent": "critic", "name_ar": AGENTS["critic"].ar, "ok": True, "provider": "rules", "ms": 0,
                "output": {"verdict": "ok", "score": None, "issues": [], "note": "فحص آلي فقط: الرسم بسيط والأوامر سليمة"}, "tools_used": ["validate_actions"]}
        st["steps"].append(step); st["outputs"]["critic"] = step["output"]
        emit({"type": "agent_done", "agent": "critic", "ok": True, "ms": 0, "provider": "rules"})
        line = {"agent": "critic", "name_ar": AGENTS["critic"].ar, "text": "شفت الرسمة: الأوامر سليمة والطبقات مرتبة، ماكو شي يحتاج تعديل. عاشت إيدك يا رسام 👌"}
        emit({"type": "chat", **line})
        return {"idx": idx + 1, "steps": st["steps"], "outputs": st["outputs"], "executed": st["executed"],
                "meeting": list(st.get("meeting") or []) + [line]}
    for a in group:
        emit({"type": "agent_start", "agent": a, "name_ar": AGENTS[a].ar})
    results = await asyncio.gather(*[run_agent(AGENTS[a], st, client, emit) for a in group])
    upd: State = {"steps": st["steps"], "outputs": st["outputs"], "executed": st["executed"] + len(group), "idx": idx + 1}
    meeting = list(st.get("meeting") or [])
    for step in results:
        if step.get("chat"):
            line = {"agent": step["agent"], "name_ar": AGENTS[step["agent"]].ar, "text": step["chat"]}
            meeting.append(line); emit({"type": "chat", **line})
        a = step["agent"]
        st["steps"].append(step)
        if step.get("ok"):
            st["outputs"][a] = step["output"]
        if a == "drawing" and "report" in step:
            upd["drawing_report"] = step["report"]
            st["drawing_report"] = step["report"]
        emit({"type": "agent_done", "agent": a, "ok": step.get("ok"), "ms": step.get("ms"), "provider": step.get("provider"),
              "error": step.get("error"), "summary": summarize(a, step.get("output"))})
    for k in ("kb_hits", "checks"):
        if st.get(k) is not None:
            upd[k] = st[k]
    # المشرف بعد كل مرحلة
    if "planner" in group:
        stages = supervisor.extend_after_plan(st["kind"], stages, idx, st["outputs"].get("planner"), settings.max_agent_steps)
        upd["stages"] = stages
        emit({"type": "plan_update", "stages": stages})
    if "character_bible" in group and isinstance(st["outputs"].get("character_bible"), dict):
        cb = st["outputs"]["character_bible"]
        stored_names = {s.get("name") for s in st.get("stored_characters", [])}
        try:
            if cb.get("name") and (st["kind"] == "character" or cb.get("name") not in stored_names or st["payload"].get("save_character")):
                doc = tools.CharacterStore().put(cb, note="" if cb.get("name") not in stored_names else str(st["payload"].get("message", ""))[:200])
                upd["character_saved"] = {"name": doc["name"], "version": doc["version"]}
                emit({"type": "character_saved", "name": doc["name"], "version": doc["version"]})
        except (ValueError, OSError) as e:
            emit({"type": "warning", "message": f"ما انحفظ ملف الشخصية: {e}"})
    fix_reason = None
    if group == ["drawing"] or "drawing" in group:
        st["continue_draw"] = None; upd["continue_draw"] = None
        d = st["outputs"].get("drawing") or {}
        if d.get("next") == "continue" and st.get("continues_left", 0) > 0 and st["executed"] + len(group) < settings.max_agent_steps:
            # الرسام قال «باقي أجزاء»: دور ثاني يكمل نفس الرسمة (مثل التطبيق)، قبل الفحص والنقد
            st["continue_draw"] = d; upd["continue_draw"] = d; upd["continues_left"] = st["continues_left"] - 1
            stages = (upd.get("stages") or stages)
            stages = stages[:idx + 1] + [["drawing"]] + stages[idx + 1:]
            upd["stages"] = stages
            emit({"type": "continue", "agent": "drawing", "parts": ((st.get("drawing_report") or {}).get("stats") or {}).get("parts", [])})
            upd["meeting"] = meeting
            return upd
    if "drawing" in group:
        # مدير الاستمرارية (حسابي، بدون نموذج): إذا الرسمة بيها إطارات، نفحص تغير الألوان/المكان/الأجزاء بينها
        acts = (st["outputs"].get("drawing") or {}).get("actions") or []
        if any(a.get("t") == "frame_new" for a in acts):
            try:
                cont = studio.continuity(acts, allowed_changes=None)
            except (KeyError, TypeError, ValueError):
                cont = None
            if cont is not None:
                upd["continuity"] = cont; st["continuity"] = cont
                txt = ("فحصت الإطارات واحد واحد: الألوان والأماكن ثابتة، ماكو شي طفر 👍" if cont["ok"] else
                       "لاحظت بالإطارات: " + "؛ ".join(i["ar"] for i in cont["issues"][:3]))
                line = {"agent": "continuity", "name_ar": "مدير الاستمرارية", "text": txt}
                meeting.append(line); emit({"type": "chat", **line})
        rep = st.get("drawing_report") or {}
        if not rep.get("ok") or rep.get("problems"):
            fix_reason = "الفحص الآلي: " + "؛ ".join((rep.get("problems") or ["الأوامر ما نفعت"])[:4])
    if "critic" in group:
        cr = st["outputs"].get("critic") or {}
        major = [i for i in (cr.get("issues") or []) if isinstance(i, dict) and str(i.get("severity", "")).lower() in ("high", "major", "عالي", "عالية", "جوهري", "كبير")]
        if cr.get("verdict") == "fix" and (major or not cr.get("issues") is None) and "drawing" in st["outputs"]:
            fix_reason = "الناقد: " + "؛ ".join(f"{i.get('what')} ← {i.get('fix')}" for i in (major or cr.get("issues") or [])[:4] if isinstance(i, dict))
    if fix_reason and st["fixes_left"] > 0 and st["executed"] + len(group) < settings.max_agent_steps:
        st["outputs"]["critic"] = {**(st["outputs"].get("critic") or {}), "auto": fix_reason}
        stages = (upd.get("stages") or stages)
        stages = stages[:idx + 1] + [["drawing"]] + stages[idx + 1:]
        upd["stages"] = stages; upd["fixes_left"] = st["fixes_left"] - 1
        emit({"type": "revise", "agent": "drawing", "reason": fix_reason})
    upd["meeting"] = meeting
    return upd


def summarize(agent: str, o: Any) -> str:
    if not isinstance(o, dict):
        return ""
    try:
        if agent == "planner": return str(o.get("goal", ""))[:160]
        if agent == "art_director": return f"{o.get('style', '')} | " + ", ".join(str(c.get("hex", c)) if isinstance(c, dict) else str(c) for c in (o.get("palette") or [])[:6])
        if agent == "character_bible": return f"{o.get('name', '')}: " + ", ".join(f"{k}={v}" for k, v in list((o.get("colors") or {}).items())[:4])
        if agent == "drawing": return f"{len(o.get('actions', []))} أمر رسم | {o.get('say', '')[:100]}"
        if agent == "critic": return f"{o.get('verdict')} ({o.get('score')}) " + "؛ ".join(str(i.get("what", i)) if isinstance(i, dict) else str(i) for i in (o.get("issues") or [])[:2])
        if agent == "animator": return f"{o.get('method')} {o.get('fps')}fps، {len(o.get('frames') or [])} إطار"
        if agent == "storyboard": return f"{len(o.get('shots') or [])} لقطة"
        if agent == "background": return f"{o.get('setting', '')} | {len(o.get('elements') or [])} عنصر"
        if agent == "dialogue": return f"{len(o.get('lines') or [])} سطر حوار"
        if agent == "researcher": return f"{len(o.get('facts') or [])} معلومة من الكتب، {len(o.get('inferred') or [])} استنتاج"
        if agent == "qa": return ("نجح" if o.get("passed") else "فيه مشاكل") + " | " + str(o.get("report", ""))[:120]
        if agent == "code_engineer": return str(o.get("root_cause", ""))[:160]
        if agent == "production": return f"{len(o.get('stages') or [])} مرحلة | {o.get('export')}"
        if agent == "comedy_director": return f"{o.get('premise', '')[:100]} | {len(o.get('beats') or [])} beat"
        if agent == "scene_breakdown": return f"{len(o.get('scenes') or [])} مشهد"
        if agent == "camera_director": return f"{len(o.get('shots') or [])} لقطة كاميرا"
        if agent == "hands": return f"{len(o.get('hands') or [])} يد"
        if agent == "physics": return f"{len(o.get('moves') or [])} حركة"
        if agent == "geometry": return f"{len(o.get('shapes') or [])} شكل بناء"
        if agent == "turnaround": return f"{len(o.get('views') or [])} زاوية"
        if agent == "world_keeper": return f"{len(o.get('places') or [])} مكان، {len(o.get('relations') or [])} علاقة"
    except Exception:  # noqa: BLE001
        return ""
    return ""


def route_next(st: State):
    return "stage" if st["idx"] < len(st["stages"]) else "finish"


def _lines(title: str, items, fmt) -> str:
    items = [i for i in (items or []) if i]
    return (title + "\n" + "\n".join("• " + fmt(i) for i in items[:12])) if items else ""


def compose_reply(st: State) -> str:
    out = st.get("outputs", {}); k = st.get("kind"); parts = []
    if "drawing" in out:
        parts.append(out["drawing"].get("say") or "رسمتها بأوامر المحرك.")
    if k == "story" and out.get("dialogue"):
        parts.append(_lines("الحوار:", out["dialogue"].get("lines"), lambda l: f"{l.get('speaker')}: {l.get('text')}" if isinstance(l, dict) else str(l)))
    if out.get("storyboard") and k in ("story", "scene", "production"):
        parts.append(_lines("اللقطات:", out["storyboard"].get("shots"), lambda s: f"{s.get('n', '')} {s.get('camera', '')}: {s.get('action', '')} ({s.get('duration_s', '?')} ث)" if isinstance(s, dict) else str(s)))
    if k == "research" and out.get("researcher"):
        r = out["researcher"]; parts.append(str(r.get("answer", "")))
        parts.append(_lines("من الكتب:", r.get("facts"), lambda f: f"{f.get('text')} — {f.get('book')} ص{f.get('page')}" if isinstance(f, dict) else str(f)))
        parts.append(_lines("استنتاج (مو من الكتب):", r.get("inferred"), str))
    if k == "code" and out.get("code_engineer"):
        c = out["code_engineer"]
        parts.append(f"التشخيص: {c.get('diagnosis')}\nالسبب المرجح: {c.get('root_cause')}")
        parts.append(_lines("الإصلاح المقترح (ما انطبق على الكود تلقائياً):", c.get("fix"), lambda f: f"{f.get('file')}: {f.get('change')}" if isinstance(f, dict) else str(f)))
        parts.append(_lines("اختبارات:", c.get("tests"), str))
    if k == "production" and out.get("production"):
        parts.append(_lines("مراحل الإنتاج:", out["production"].get("stages"), lambda s: f"{s.get('name')} ← {s.get('owner_agent')}" if isinstance(s, dict) else str(s)))
    if out.get("animator"):
        a = out["animator"]; parts.append(f"خطة التحريك: {a.get('method')}، {a.get('fps')} إطار/ث، {len(a.get('frames') or [])} إطار.")
    if out.get("critic") and out["critic"].get("issues"):
        parts.append(_lines("ملاحظات الناقد:", out["critic"]["issues"], lambda i: f"{i.get('what')} ← {i.get('fix')}" if isinstance(i, dict) else str(i)))
    if out.get("comedy_director") and k in ("episode", "story", "animation", "scene"):
        c = out["comedy_director"]
        parts.append(("الفكرة: " + str(c.get("premise", ""))) if c.get("premise") else "")
        parts.append(_lines("النكتة خطوة بخطوة:", c.get("beats"), lambda b: f"{b.get('t', '')}ث: {b.get('what', '')}" if isinstance(b, dict) else str(b)))
    if out.get("scene_breakdown") and k == "episode":
        sc = out["scene_breakdown"].get("scenes") or []
        parts.append(_lines("المشاهد:", sc, lambda x: f"مشهد {x.get('n', '')} ({x.get('place', '')}): {len(x.get('shots') or [])} لقطة" if isinstance(x, dict) else str(x)))
    if out.get("camera_director") and k == "episode":
        parts.append(_lines("الكاميرا:", out["camera_director"].get("shots"), lambda x: f"لقطة {x.get('n', '')}: {x.get('why', '')} ← {x.get('transition', '')}" if isinstance(x, dict) else str(x)))
    if out.get("hands") and out["hands"].get("avoid"):
        parts.append(_lines("انتباه للإيادي:", out["hands"]["avoid"], str))
    if out.get("qa"):
        parts.append("ضمان الجودة: " + str(out["qa"].get("report", ""))[:400])
    return "\n\n".join(p for p in parts if p and p.strip())


def episode_shots(out: dict) -> list[dict]:
    """لقطات الحلقة: من الستوري بورد، وإذا ماكو فمن تقطيع المشاهد."""
    sb = (out.get("storyboard") or {}).get("shots") if isinstance(out.get("storyboard"), dict) else None
    if isinstance(sb, list) and sb:
        return [s for s in sb if isinstance(s, dict)]
    sbd = out.get("scene_breakdown") if isinstance(out.get("scene_breakdown"), dict) else {}
    return [sh for sc in (sbd.get("scenes") or []) if isinstance(sc, dict) for sh in (sc.get("shots") or []) if isinstance(sh, dict)]


async def node_finish(st: State, config: RunnableConfig) -> State:
    reply = compose_reply(st)
    if st.get("kind") == "episode":
        est = studio.production_estimate(episode_shots(st.get("outputs", {})))
        reply += (f"\n\nتقدير الإنتاج: {est['shots']} لقطة، {est['duration_s']} ثانية، {est['frames_drawn']} إطار مرسوم "
                  f"(على {est['on']}s بـ{est['fps']} إطار/ث)، وقت متوقع ~{est['est_minutes']} دقيقة رسم بالسيرفر."
                  "\n\nموافق نبدي الإنتاج؟ (الموافقة تحفظ اقتراحات ذاكرة العالم وتبدي اللقطات وحدة وحدة)")
    failed = [s["agent"] for s in st.get("steps", []) if not s.get("ok")]
    status = st.get("status") if st.get("status") == "partial" else ("partial" if failed else "completed")
    return {"result_text": reply, "status": status}


_b = StateGraph(State)
_b.add_node("supervisor", node_supervisor)
_b.add_node("stage", node_stage)
_b.add_node("finish", node_finish)
_b.set_entry_point("supervisor")
_b.add_conditional_edges("supervisor", route_next, {"stage": "stage", "finish": "finish"})
_b.add_conditional_edges("stage", route_next, {"stage": "stage", "finish": "finish"})
_b.add_edge("finish", END)
graph = _b.compile()


async def run_workflow(payload: dict, client: ModelClient, emit: Callable[[dict], None] | None = None) -> dict:
    t0 = time.monotonic()
    st = await graph.ainvoke({"payload": payload}, config={"configurable": {"client": client, "emit": emit or (lambda e: None)},
                                                          "recursion_limit": 40})
    out = st.get("outputs", {})
    return {
        "kind": st.get("kind"), "dialect": st.get("dialect"), "status": st.get("status"),
        "team": [a for s in st.get("stages", []) for a in s],
        "selected_agents": [s["agent"] for s in st.get("steps", [])],
        "steps": st.get("steps", []), "outputs": out,
        "drawing": out.get("drawing"), "drawing_report": st.get("drawing_report"),
        "character_saved": st.get("character_saved"), "checks": st.get("checks"), "meeting": st.get("meeting", []),
        "continuity": st.get("continuity"),
        "approval": ({"needed": True, "what": "episode_production", "production": studio.production_estimate(episode_shots(out)),
                      "memory_proposals": out.get("world_keeper")} if st.get("kind") == "episode" else None),
        "reply": st.get("result_text", ""), "ms": int((time.monotonic() - t0) * 1000),
    }
