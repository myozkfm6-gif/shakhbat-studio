"""طبقة المتخصصين (Shakhbat Specialized Agent Layer): سجل موحد للمتخصصين الـ15 + أدوات الاستوديو.

كل متخصص: معرّف، اسم، إصدار، وصف، قدرات، مدخل/مخرج، متطلبات موارد، تصنيف تشغيل، حالة صادقة، وبديل إذا موجود.
الحالة تعكس الواقع على هذا السيرفر (معالجين اثنين، 7.6 ج.ب رام، بدون GPU، والنموذج المحلي ياخذ ~5.3 ج.ب):
  active       يشتغل فعلاً ومفحوص
  substitute   الأداة الأصلية ما تنفع هنا؛ اشتغل بديل خفيف حقيقي (مذكور) ومفحوص
  blocked      يحتاج موارد/مفتاح/ترخيص مو متوفر (السبب مكتوب)
  reference    مرجع للتصميم بس؛ ما ندمجه (السبب مكتوب)
التشغيل الثقيل يمر من guarded: طابور (واحد بالمرة)، توقيت، سجل آخر مهمة وخطأ، بدون أسرار بالسجل.
"""
from __future__ import annotations

import io
import os
import tempfile
import threading
import time
from typing import Any, Callable

CLASS = {"cpu": "CPU Compatible", "gpu_rec": "GPU Recommended", "gpu_req": "GPU Required", "api": "External API", "exp": "Optional/Experimental"}

S = [
    # ===== A. الرؤية =====
    dict(id="visual_dissector", name="مشرّح الصور", ref="SAM2 (Meta, Apache-2.0)", group="vision", cls="gpu_rec",
         status="substitute", tool="photo_cartoon",
         why="SAM2 يحتاج GPU أو ذاكرة كبيرة وبطيء على معالجين؛ البديل: تقسيم المناطق بالألوان (k-means + حدود OpenCV) يطلع أقنعة كطبقات بالمحرك",
         caps=["أقنعة مناطق كطبقات", "حدود أشكال", "لوحة ألوان"], inp="صورة", out="أوامر رسم بطبقات + لوحة ألوان + نسبة الأبعاد"),
    dict(id="object_locator", name="محدد العناصر", ref="GroundingDINO (Apache-2.0)", group="vision", cls="gpu_rec",
         status="blocked", why="نموذج ~700 م.ب يحتاج GPU للسرعة؛ على هذا السيرفر يزاحم النموذج المحلي على الرام", caps=["نص عربي → صناديق"], inp="صورة + نص", out="bboxes"),
    dict(id="scene_interpreter", name="مفسّر المشهد", ref="Florence-2-base (MIT)", group="vision", cls="cpu",
         status="blocked", why="يشتغل على CPU بس يحتاج ~1 ج.ب رام وثواني لكل صورة؛ الرام الحرة بالسيرفر ما تكفي ويا النموذج المحلي. ممكن على GitHub runner",
         caps=["وصف منظم للمشهد"], inp="صورة", out="JSON مشهد"),
    dict(id="pose_analyst", name="محلل الوضعيات", ref="MediaPipe Pose Landmarker lite (Apache-2.0)", group="vision", cls="cpu",
         status="active", tool="pose", why="", caps=["فيديو حركة → هيكل 2D", "مفاصل بثقة", "أوامر رسم لكل إطار"], inp="فيديو", out="keyframes + أوامر رسم"),
    dict(id="limb_hand", name="محلل الأطراف واليد", ref="OpenPose (ترخيص أكاديمي غير تجاري)", group="vision", cls="gpu_req",
         status="reference", why="ترخيصه يمنع الاستعمال التجاري ويحتاج GPU؛ نعتمد MediaPipe للجسم ووكيل «خبير الأيادي» للنصائح",
         caps=["مفاصل الأصابع"], inp="صورة", out="keypoints"),
    # ===== B. الذاكرة =====
    dict(id="world_memory", name="ذاكرة العالم", ref="graphiti (Apache-2.0)", group="memory", cls="exp",
         status="substitute", tool="memory", why="graphiti يحتاج قاعدة رسوم (Neo4j) ونموذج للاستخراج؛ البديل: ذاكرة مشروع JSON بأماكن وعلاقات وحقائق وكشف تناقض، ووكيل «حارس العالم» يقترح والمستخدم يوافق",
         caps=["أماكن", "علاقات", "حقائق", "كشف تناقض"], inp="حقائق", out="ملخص للوكلاء"),
    dict(id="artist_prefs", name="ذاكرة تفضيلات الفنان", ref="mem0 (Apache-2.0)", group="memory", cls="exp",
         status="substitute", tool="memory", why="mem0 يحتاج قاعدة متجهات ونموذج تضمين؛ البديل: تفضيلات تنحفظ بس بعد تأكيد المستخدم، ويكدر يشوفها ويعدلها ويمسحها",
         caps=["تفضيلات مؤكدة فقط", "مراجعة وحذف"], inp="تعديل مؤكد", out="تفضيلات"),
    # ===== C. الصوت =====
    dict(id="dialogue_timing", name="توقيت الحوار", ref="whisperX (BSD-2)", group="audio", cls="gpu_rec",
         status="blocked", why="يحتاج GPU أو رام كبيرة لنموذج Whisper ودقة اللهجة العراقية ما انفحصت؛ مرشح للتشغيل على GitHub runner", caps=["توقيت الكلمات لمزامنة الفم"], inp="صوت", out="timestamps"),
    dict(id="speaker_identity", name="فصل المتحدثين", ref="pyannote.audio (MIT، أوزان بشروط)", group="audio", cls="gpu_rec",
         status="blocked", why="الأوزان مقيدة وتحتاج مفتاح Hugging Face وقبول شروطها من المستخدم؛ فصل متحدثين بس، بدون تحديد هوية أشخاص حقيقيين",
         caps=["مقاطع لكل متحدث"], inp="صوت", out="segments"),
    dict(id="sound_events", name="محلل الأصوات", ref="CLAP (LAION, CC0/MIT)", group="audio", cls="cpu",
         status="blocked", why="~600 م.ب رام إضافية؛ ما تكفي ويا النموذج المحلي", caps=["تصنيف مؤثرات صوتية"], inp="صوت", out="أحداث صوتية"),
    # ===== D. الهندسة =====
    dict(id="workflow_operator", name="مشغّل المتصفح", ref="agent-browser", group="engineering", cls="exp",
         status="reference", why="تشغيل متصفح بشكل آلي على السيرفر خطر أمني (جلسات وأسرار)؛ ما ندمجه", caps=[], inp="-", out="-"),
    dict(id="visual_qa", name="فاحص الواجهة البصري", ref="testzeus-hercules", group="engineering", cls="exp",
         status="reference", why="فحص المحاكي الحالي (team.sh) ولقطات Robolectric يغطون نفس الشي؛ ما نضيف أداة كبيرة مكررة", caps=[], inp="-", out="-"),
    dict(id="asset_3d", name="مهندس أصول 3D", ref="blender-ai-agent", group="engineering", cls="exp",
         status="blocked", why="يحتاج Blender (~300 م.ب) ونموذج قوي؛ الاستوديو ثنائي الأبعاد والسيرفر ما يتحمل", caps=[], inp="-", out="-"),
    dict(id="procedural_asset", name="الأصول الإجرائية", ref="Procedura", group="engineering", cls="exp",
         status="reference", why="متطلباته (Blender/OpenSCAD/MCP) غير متوفرة ومصدره ما انفحص؛ مرجع بس", caps=[], inp="-", out="-"),
    dict(id="runtime_investigator", name="محقق الأعطال", ref="autoQA (مرجع)", group="engineering", cls="api",
         status="substitute", tool="code_engineer", why="البديل: وكيل «مهندس الكود» يقرا تقرير الأخطاء من مركز الأخطاء بالتطبيق ويقترح سبب وإصلاح واختبار (اقتراح بس)",
         caps=["تشخيص من سجل", "اقتراح إصلاح واختبار"], inp="تقرير أخطاء", out="سبب + إصلاح + اختبارات"),
]
TOOLS = [
    dict(id="style_measure", name="قياس الأسلوب", status="active", cls="cpu", caps=["سماكة الخط", "لون الخط", "لوحة الألوان"]),
    dict(id="photo_cartoon", name="صورة ← كرتون", status="active", cls="cpu", caps=["طبقات بالمحرك", "نفس الأبعاد"]),
    dict(id="inbetween", name="الإطارات الوسيطة", status="active", cls="cpu", caps=["وضعيتين → حركة"]),
    dict(id="continuity", name="مدير الاستمرارية", status="active", cls="cpu", caps=["لون", "مكان", "اختفاء"]),
    dict(id="camera", name="الكاميرا الافتراضية", status="active", cls="cpu", caps=["زوم", "تحريك", "اهتزاز", "متابعة"]),
    dict(id="replay", name="إعادة الرسم", status="active", cls="cpu", caps=["ضربة بضربة"]),
    dict(id="estimate", name="مدير الإنتاج", status="active", cls="cpu", caps=["لقطات", "إطارات", "وقت"]),
    dict(id="memory", name="ذاكرة المشروع", status="active", cls="cpu", caps=["أماكن", "علاقات", "تفضيلات"]),
    dict(id="pose", name="فيديو ← هيكل", status="active", cls="cpu", caps=["MediaPipe"]),
]
_lock = threading.Semaphore(1)       # أداة ثقيلة وحدة بالمرة (السيرفر معالجين)
_runs: dict[str, dict] = {}


def guarded(sid: str, fn: Callable, *a, **kw):
    """يشغّل أداة ثقيلة بالطابور ويسجل آخر تشغيل (بدون محتوى الملفات أو أسرار)."""
    t0 = time.monotonic()
    with _lock:
        waited = time.monotonic() - t0; t1 = time.monotonic()
        try:
            r = fn(*a, **kw)
            _runs[sid] = {"at": int(time.time()), "ok": True, "ms": int((time.monotonic() - t1) * 1000), "queued_ms": int(waited * 1000), "count": _runs.get(sid, {}).get("count", 0) + 1}
            return r
        except Exception as e:
            _runs[sid] = {"at": int(time.time()), "ok": False, "ms": int((time.monotonic() - t1) * 1000), "error": f"{type(e).__name__}: {str(e)[:160]}",
                          "count": _runs.get(sid, {}).get("count", 0) + 1}
            raise


def registry() -> list[dict[str, Any]]:
    out = []
    for s in S:
        r = {k: s[k] for k in ("id", "name", "ref", "group", "status", "why", "caps", "inp", "out")}
        r["class"] = CLASS[s["cls"]]; r["version"] = "1.0"; r["tool"] = s.get("tool")
        r["last_run"] = _runs.get(s.get("tool") or s["id"])
        out.append(r)
    for t in TOOLS:
        out.append({**t, "class": CLASS[t["cls"]], "group": "studio", "version": "1.0", "last_run": _runs.get(t["id"])})
    return out


def resources() -> dict[str, Any]:
    r: dict[str, Any] = {}
    try:
        mi = dict(l.split(":", 1) for l in open("/proc/meminfo").read().splitlines() if ":" in l)
        r["mem_total_mb"] = int(mi["MemTotal"].split()[0]) // 1024; r["mem_available_mb"] = int(mi["MemAvailable"].split()[0]) // 1024
        r["load"] = [float(x) for x in open("/proc/loadavg").read().split()[:3]]
        r["cpus"] = os.cpu_count()
        st = dict(l.split(":", 1) for l in open("/proc/self/status").read().splitlines() if ":" in l)
        r["service_rss_mb"] = int(st["VmRSS"].split()[0]) // 1024
    except (OSError, KeyError, ValueError):
        pass
    return r


def _img() -> bytes:
    from PIL import Image, ImageDraw
    im = Image.new("RGB", (320, 240), (210, 220, 230)); d = ImageDraw.Draw(im)
    d.ellipse([110, 40, 210, 140], fill=(240, 200, 160), outline=(20, 20, 20), width=3); d.rectangle([125, 140, 195, 220], fill=(160, 50, 60))
    b = io.BytesIO(); im.save(b, "PNG"); return b.getvalue()


def self_test(sid: str) -> dict[str, Any]:
    """فحص حقيقي سريع للمتخصص/الأداة (بيانات اصطناعية، بدون ملفات المستخدم). الي حالته blocked/reference يرجع حالته بدون ادعاء."""
    from app import protocol, studio
    known = {s["id"]: s for s in S} | {t["id"]: t for t in TOOLS}
    if sid not in known:
        raise KeyError(sid)
    spec = known[sid]
    tool = spec.get("tool") or sid
    if spec["status"] in ("blocked", "reference"):
        return {"id": sid, "result": spec["status"].upper(), "detail": spec.get("why", "")}
    t0 = time.monotonic()
    try:
        if tool == "photo_cartoon":
            r = guarded(tool, studio.photo_to_cartoon, _img(), 6)
            c = protocol.check({"actions": r["actions"]}); ok = not c.rejected and len(r["stats"]["layers"]) >= 3
            detail = f"{len(c.actions)} أمر، طبقات {r['stats']['layers']}"
        elif tool == "style_measure":
            from PIL import Image
            r = guarded(tool, studio.measure_style, [Image.open(io.BytesIO(_img()))]); ok = r["line"]["size"] >= 2
            detail = f"خط {r['line']['color']} بحجم {r['line']['size']}"
        elif tool == "pose":
            from app import pose
            av, why = pose.available()
            if not av:
                return {"id": sid, "result": "BLOCKED", "detail": why}
            import cv2
            import numpy as np
            with tempfile.NamedTemporaryFile(suffix=".mp4", delete=False) as f:
                path = f.name
            vw = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"mp4v"), 8, (160, 160))
            for i in range(6):
                vw.write(np.full((160, 160, 3), 200 + i, np.uint8))
            vw.release()
            data = open(path, "rb").read(); os.unlink(path)
            try:
                guarded(tool, pose.video_to_skeleton, data, 6, 8); ok = True; detail = "النموذج اشتغل"
            except ValueError as e:   # فيديو بدون شخص: النموذج اشتغل وما لگى شخص = المتوقع
                ok = "ما لگيت شخص" in str(e); detail = "النموذج انحمل واشتغل على فيديو اصطناعي بدون شخص (النتيجة الصحيحة: ماكو شخص)"
        elif tool == "inbetween":
            A = [{"t": "part", "name": "a"}, {"t": "line", "pts": [[100, 100], [200, 100]]}]
            B = [{"t": "part", "name": "a"}, {"t": "line", "pts": [[100, 100], [200, 300]]}]
            r = studio.inbetween(protocol.check({"actions": A}).actions, protocol.check({"actions": B}).actions, 2); ok = r["frames"] == 4; detail = f"{r['frames']} إطار"
        elif tool == "continuity":
            acts = protocol.check({"actions": [{"t": "part", "name": "a"}, {"t": "fill_ellipse", "cx": 100, "cy": 100, "rx": 20, "ry": 20, "color": "#FF0000"},
                                               {"t": "frame_new"}, {"t": "part", "name": "a"}, {"t": "fill_ellipse", "cx": 900, "cy": 100, "rx": 20, "ry": 20, "color": "#00FF00"}]}).actions
            r = studio.continuity(acts); ok = {i["kind"] for i in r["issues"]} >= {"color", "jump"}; detail = f"{len(r['issues'])} ملاحظة"
        elif tool in ("camera", "replay"):
            from app import render as rd
            acts = protocol.check({"actions": [{"t": "part", "name": "a"}, {"t": "fill_ellipse", "cx": 500, "cy": 500, "rx": 100, "ry": 100, "color": "#A04858"},
                                               {"t": "ellipse", "cx": 500, "cy": 500, "rx": 100, "ry": 100}]}).actions
            fr = rd.render(acts)["frames"] * 3
            g = studio.gif(studio.apply_camera(fr, [{"at": 0, "zoom": 1}, {"at": 1, "zoom": 2}], acts, 120)) if tool == "camera" else studio.gif(studio.replay(acts))
            ok = g[:3] == b"GIF"; detail = f"GIF {len(g)} بايت"
        elif tool == "estimate":
            r = studio.production_estimate([{"n": 1, "duration_s": 2}]); ok = r["frames_drawn"] == 12; detail = f"{r['frames_drawn']} إطار"
        elif tool == "memory":
            from app import memory
            with tempfile.TemporaryDirectory() as d:
                m = memory.ProjectMemory(d); m.add("t", "places", {"name": "س", "x": 1}); r = m.add("t", "places", {"name": "س", "x": 2})
                ok = bool(r["conflicts"]); detail = "كشف التناقض اشتغل"
        elif tool == "code_engineer":
            return {"id": sid, "result": "ACTIVE (LLM)", "detail": "يعتمد على النموذج؛ ينفحص ضمن اختبارات الفريق"}
        else:
            return {"id": sid, "result": "NOT TESTED", "detail": "ماكو فحص ذاتي"}
    except Exception as e:  # noqa: BLE001
        return {"id": sid, "result": "FAIL", "detail": f"{type(e).__name__}: {str(e)[:200]}", "ms": int((time.monotonic() - t0) * 1000)}
    return {"id": sid, "result": "PASS" if ok else "FAIL", "detail": detail, "ms": int((time.monotonic() - t0) * 1000)}
