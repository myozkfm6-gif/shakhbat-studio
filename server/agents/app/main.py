"""خادم وكلاء شخبط. يسمع على 127.0.0.1 فقط؛ التطبيق والبوت يوصلون له عبر بوابة شخبط (/team/...) بنفس مفتاح Bearer.

المسارات:
  GET  /health                 حالة الخادم والمزودات (بدون مفتاح، بدون أسرار)
  GET  /v1/agents              الوكلاء الـ13 وأدوارهم وأدواتهم وصلاحياتهم
  POST /v1/run                 تشغيل متزامن (متوافق مع الحزمة الأصلية)
  POST /v1/jobs                تشغيل كمهمة → job_id
  GET  /v1/jobs/{id}           حالة المهمة: الوكيل الحالي، المراحل، النتيجة، الزمن
  GET  /v1/jobs/{id}/events    بث مباشر (Server-Sent Events) لتقدم الوكلاء
  DELETE /v1/jobs/{id}         إلغاء
  GET  /v1/jobs                آخر المهام
  GET/PUT /v1/characters[/name] ذاكرة الشخصيات
  GET  /v1/usage               استهلاك كل وكيل وكل مزود
  GET  /v1/jobs/{id}/render/{png|steps|anim}  رسم المهمة بمحرك البوت (بدون التطبيق)
  POST /v1/render              نفس الشي لأوامر رسم مباشرة
  — أدوات الاستوديو (م7) —
  GET  /v1/styles[/id]          أدلة الأسلوب (أسلوب الحلقة المرجعية مقاس من الفيديو)
  POST /v1/media/style          صور (جسم الطلب PNG/JPEG) ← قياس أسلوب جديد
  POST /v1/media/photo-cartoon  صورة ← رسمة كرتونية بطبقات بأوامر المحرك (?colors=&format=json|png)
  POST /v1/media/pose           فيديو حركة بشرية ← هيكل حركة ثنائي الأبعاد وأوامر رسم
  POST /v1/studio/inbetween     وضعيتين ← إطارات وسيطة
  POST /v1/studio/continuity    فحص الاستمرارية بين الإطارات
  POST /v1/studio/estimate      تقدير الإنتاج من اللقطات
  POST /v1/studio/camera        كاميرا افتراضية على إطارات الرسمة (GIF)
  POST /v1/studio/replay        إعادة الرسم ضربة بضربة (GIF)
  GET/POST/DELETE /v1/projects/{id}/memory[/item]  ذاكرة المشروع والعالم
  PUT  /v1/projects/{id}/style  أسلوب المشروع
  POST /v1/jobs/{id}/approve    موافقة المستخدم على حلقة: يحفظ مقترحات العالم ويبدي إنتاج اللقطات
  GET  /v1/specialists          سجل المتخصصين (حالة، تصنيف، موارد)؛ POST /v1/specialists/{id}/test فحص حقيقي
"""
from __future__ import annotations

import asyncio
import io
import json
import secrets
import time
from collections import defaultdict, deque
from contextlib import asynccontextmanager

from fastapi import Depends, FastAPI, HTTPException, Request
from fastapi.responses import JSONResponse, Response, StreamingResponse

from app import tools
from app.agents import AGENTS
from app.config import settings
from app.jobs import JobManager
from app.model_client import ModelClient
from app.schemas import AgentStep, CharacterIn, RunRequest, RunResponse

STATE: dict = {}


@asynccontextmanager
async def lifespan(app: FastAPI):
    client = STATE.get("client") or ModelClient()
    STATE["client"] = client
    STATE["jobs"] = JobManager(client)
    yield
    await client.close()


app = FastAPI(title=settings.app_name, version="1.0.0", lifespan=lifespan)
_hits: dict[str, deque] = defaultdict(deque)


@app.middleware("http")
async def guard(request: Request, call_next):
    # حد حجم الطلب وحد المعدل لكل عنوان (البوابة ترسل العنوان الأصلي بـX-Forwarded-For)
    n = int(request.headers.get("content-length") or 0)
    limit = settings.max_upload_bytes if request.url.path.startswith("/v1/media/") else settings.max_body_bytes
    if n > limit:
        return JSONResponse({"detail": "الطلب كبير"}, 413)
    if request.url.path.startswith("/v1/") and request.method in ("POST", "PUT", "DELETE"):
        ip = request.headers.get("x-forwarded-for", request.client.host if request.client else "?").split(",")[0].strip()
        q = _hits[ip]; now = time.time()
        while q and q[0] < now - 60:
            q.popleft()
        if len(q) >= settings.rate_limit_per_minute:
            return JSONResponse({"detail": "طلبات هواية، انتظر دقيقة"}, 429)
        q.append(now)
    try:
        return await call_next(request)
    except Exception:  # noqa: BLE001 — ما نكشف تفاصيل داخلية
        return JSONResponse({"detail": "خطأ داخلي"}, 500)


def auth(request: Request):
    token = settings.bearer()
    if not token:
        raise HTTPException(503, "مفتاح الخادم غير مضبوط")
    got = request.headers.get("authorization", "")
    if not secrets.compare_digest(got.encode(), ("Bearer " + token).encode()):
        raise HTTPException(401, "Unauthorized")


def jobs() -> JobManager:
    return STATE["jobs"]


@app.get("/health")
async def health():
    c: ModelClient = STATE["client"]
    return {"status": "ok", "agents": len(AGENTS), "providers": [{k: p[k] for k in ("id", "model", "has_key", "benched_seconds")} for p in c.describe()],
            "model_configured": bool(c.providers), "active_jobs": jobs().active()}


@app.get("/v1/agents", dependencies=[Depends(auth)])
async def agents():
    return {"agents": [a.public() for a in AGENTS.values()], "supervisor": "graph supervisor (rules + planner suggestions)",
            "engine": tools.ENGINE}


def _payload(req: RunRequest) -> dict:
    return req.model_dump()


@app.post("/v1/run", response_model=RunResponse, dependencies=[Depends(auth)])
async def run(req: RunRequest):
    try:
        j = jobs().submit(_payload(req))
    except OverflowError as e:
        raise HTTPException(429, str(e))
    try:
        await asyncio.shield(j.task)
    except asyncio.CancelledError:
        pass
    if j.status in ("failed", "timeout", "cancelled") or not j.result:
        raise HTTPException(504 if j.status == "timeout" else 502, j.error or j.status)
    r = j.result
    steps = [AgentStep(agent=s["agent"], purpose=AGENTS[s["agent"]].role,
                       output=json.dumps(s.get("output"), ensure_ascii=False) if s.get("ok") else ("خطأ: " + str(s.get("error")))) for s in r["steps"]]
    return RunResponse(request_id=j.id, selected_agents=r["selected_agents"], steps=steps, result=r["reply"],
                       status=r["status"], kind=r["kind"], drawing=r["drawing"], drawing_report=r["drawing_report"], detail=r)


@app.post("/v1/jobs", dependencies=[Depends(auth)])
async def create_job(req: RunRequest):
    try:
        j = jobs().submit(_payload(req))
    except OverflowError as e:
        raise HTTPException(429, str(e))
    return {"job_id": j.id, "status": j.status}


@app.get("/v1/jobs", dependencies=[Depends(auth)])
async def list_jobs():
    return {"jobs": [j.view(False) for j in list(jobs().jobs.values())[-30:]]}


@app.get("/v1/jobs/{jid}", dependencies=[Depends(auth)])
async def get_job(jid: str):
    j = jobs().get(jid)
    if not j:
        raise HTTPException(404, "ما موجودة")
    return j.view()


@app.delete("/v1/jobs/{jid}", dependencies=[Depends(auth)])
async def cancel_job(jid: str):
    if not jobs().cancel(jid):
        raise HTTPException(409, "المهمة مو شغالة")
    return {"job_id": jid, "status": "cancelling"}


RENDER_TYPES = {"png": ("png", "image/png"), "steps": ("steps", "image/gif"), "anim": ("anim", "image/gif")}


def _render_bytes(actions: list, kind: str) -> bytes | None:
    import io
    from app import render as rd
    res = rd.render(actions)
    buf = io.BytesIO()
    if kind == "png":
        res["image"].save(buf, "PNG", optimize=True)
    elif kind == "steps" and len(res["steps"]) > 1:
        st = res["steps"]; st[0].save(buf, "GIF", save_all=True, append_images=st[1:] + [st[-1]] * 6, duration=140, loop=0)
    elif kind == "anim" and len(res["frames"]) > 1:
        fr = [f.resize((480, 480)) for f in res["frames"]]; fr[0].save(buf, "GIF", save_all=True, append_images=fr[1:], duration=160, loop=0)
    else:
        return None
    return buf.getvalue()


async def _render_response(actions: list, kind: str) -> Response:
    if kind not in RENDER_TYPES:
        raise HTTPException(400, "النوع: png أو steps أو anim")
    if not actions:
        raise HTTPException(404, "ماكو أوامر رسم")
    data = await asyncio.to_thread(_render_bytes, actions, kind)
    if data is None:
        raise HTTPException(404, "ماكو إطارات/خطوات كافية لهذا النوع")
    return Response(data, media_type=RENDER_TYPES[kind][1])


@app.get("/v1/jobs/{jid}/render/{kind}", dependencies=[Depends(auth)])
async def job_render(jid: str, kind: str):
    j = jobs().get(jid)
    if not j:
        raise HTTPException(404, "ما موجودة")
    d = ((j.view().get("result") or {}).get("drawing") or {})
    return await _render_response(d.get("actions") or [], kind)


@app.post("/v1/render", dependencies=[Depends(auth)])
async def render_direct(body: dict):
    from app import protocol
    try:
        c = protocol.check(body)
    except protocol.ProtocolError as e:
        raise HTTPException(400, str(e))
    return await _render_response(c.actions, str(body.get("kind", "png")))


@app.get("/v1/jobs/{jid}/events", dependencies=[Depends(auth)])
async def job_events(jid: str, start: int = 0):
    j = jobs().get(jid)
    if not j:
        raise HTTPException(404, "ما موجودة")

    async def gen():
        async for e in jobs().stream(j, max(0, start)):
            yield "data: " + json.dumps(e, ensure_ascii=False) + "\n\n"
        yield "data: " + json.dumps({"type": "result", **j.view()}, ensure_ascii=False) + "\n\n"
    return StreamingResponse(gen(), media_type="text/event-stream", headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})


@app.get("/v1/characters", dependencies=[Depends(auth)])
async def characters():
    return {"characters": tools.CharacterStore().list()}


@app.get("/v1/characters/{name}", dependencies=[Depends(auth)])
async def character(name: str):
    try:
        d = tools.CharacterStore().get(name)
    except ValueError:
        raise HTTPException(400, "اسم غير صالح")
    if not d:
        raise HTTPException(404, "ما موجودة")
    return d


@app.put("/v1/characters/{name}", dependencies=[Depends(auth)])
async def put_character(name: str, c: CharacterIn):
    if c.name != name:
        raise HTTPException(400, "الاسم ما يطابق")
    try:
        d = tools.CharacterStore().put(c.model_dump(exclude={"note"}, exclude_none=True), note=c.note)
    except ValueError as e:
        raise HTTPException(400, str(e))
    return {"name": d["name"], "version": d["version"]}


@app.get("/v1/usage", dependencies=[Depends(auth)])
async def usage():
    c: ModelClient = STATE["client"]
    return {"agents": {k: v.as_dict() for k, v in c.usage.items()}, "providers": {k: v.as_dict() for k, v in c.provider_usage.items()}}


# ===================== أدوات الاستوديو (م7) =====================
from app import memory as pmem  # noqa: E402
from app import specialists, studio  # noqa: E402


async def _body(request: Request, kinds: tuple[str, ...]) -> bytes:
    ct = (request.headers.get("content-type") or "").split(";")[0].strip().lower()
    if ct == "application/json":   # التطبيق يرسل الملف base64 داخل JSON (نفس اتصاله النصي)
        import base64
        import binascii
        try:
            o = json.loads(await request.body())
            data = base64.b64decode(str(o.get("data_b64", "")), validate=False)
        except (ValueError, binascii.Error, AttributeError):
            raise HTTPException(400, "JSON بدون data_b64 صالح")
        if not data:
            raise HTTPException(400, "الملف فارغ")
        return data
    if not any(ct.startswith(k) for k in kinds):
        raise HTTPException(415, f"نوع الملف لازم يكون {' أو '.join(kinds)}")
    data = await request.body()
    if not data:
        raise HTTPException(400, "الملف فارغ")
    if len(data) > settings.max_upload_bytes:
        raise HTTPException(413, "الملف كبير")
    return data


@app.get("/v1/styles", dependencies=[Depends(auth)])
async def styles():
    return {"styles": [{"id": k, "name": v["name"], "source": v.get("source")} for k, v in studio.all_styles().items()]}


@app.get("/v1/styles/{sid}", dependencies=[Depends(auth)])
async def style(sid: str):
    s = studio.all_styles().get(sid)
    if not s:
        raise HTTPException(404, "ما موجود")
    return s


@app.post("/v1/media/style", dependencies=[Depends(auth)])
async def media_style(request: Request, name: str = "أسلوب جديد", save: bool = False):
    from PIL import Image
    import io
    data = await _body(request, ("image/",))
    try:
        st = await asyncio.to_thread(specialists.guarded, "style_measure", studio.measure_style, [Image.open(io.BytesIO(data))], name)
    except ValueError as e:
        raise HTTPException(400, str(e))
    if save:
        st = studio.save_style(st)
    return st


@app.post("/v1/media/photo-cartoon", dependencies=[Depends(auth)])
async def media_photo(request: Request, colors: int = 10, style: str = "episode_ref", format: str = "json", as_job: bool = False, mode: str = "cartoon"):
    data = await _body(request, ("image/",))
    try:
        r = await asyncio.to_thread(specialists.guarded, "photo_cartoon", studio.photo_to_cartoon, data, colors, style, 140, mode)
    except (ValueError, OSError) as e:
        raise HTTPException(400, f"ما انقرت الصورة: {e}")
    if format == "png":
        from app import protocol, render as rd
        img = await asyncio.to_thread(lambda: rd.render(protocol.check({"actions": r["actions"]}).actions)["image"])
        return Response(studio.png(img), media_type="image/png")
    if as_job:
        say = f"حولت الصورة لرسمة كرتونية بـ{len(r['stats']['layers'])} طبقات ({', '.join(r['stats']['layers'])}) وبنفس أبعادها. كل طبقة تنعدل."
        r["job_id"] = _tool_job("photo_cartoon", "صورة ← كرتون", say, r["actions"]).id
    return r


def _tool_job(tool: str, title: str, say: str, actions: list):
    return jobs().done({"message": title, "source": "app", "tool": tool}, {
        "kind": "draw", "status": "completed", "reply": say, "drawing": {"say": say, "actions": actions, "next": "wait", "canvas": "new"},
        "drawing_report": {"ok": True, "problems": [], "stats": {"acts": len(actions)}},
        "steps": [{"agent": tool, "name_ar": title, "ok": True, "ms": 0, "provider": "local-tool"}], "meeting": []})


@app.post("/v1/media/pose", dependencies=[Depends(auth)])
async def media_pose(request: Request, frames: int = 24, fps: int = 8, as_job: bool = False):
    from app import pose
    data = await _body(request, ("video/", "application/octet-stream"))
    ok, why = pose.available()
    if not ok:
        raise HTTPException(503, why)
    try:
        r = await asyncio.to_thread(specialists.guarded, "pose", pose.video_to_skeleton, data, frames, fps)
        if as_job:
            say = f"طلعت هيكل الحركة من الفيديو: {len(r['frames'])} وضعية، رسمت {sum(1 for a in r['actions'] if a['t'] == 'frame_new') + 1} إطار بطبقة لكل عضو. عدّل أي إطار أو ارسم الشخصية فوك الهيكل."
            r["job_id"] = _tool_job("pose", "فيديو ← هيكل حركة", say, r["actions"]).id
        return r
    except ValueError as e:
        raise HTTPException(400, str(e))
    except RuntimeError as e:
        raise HTTPException(503, str(e))


def _acts(body: dict, key: str = "actions") -> list:
    from app import protocol
    try:
        c = protocol.check({"actions": body.get(key) or []})
    except protocol.ProtocolError as e:
        raise HTTPException(400, str(e))
    if c.rejected:
        raise HTTPException(400, "أوامر مرفوضة: " + "؛ ".join(c.rejected[:3]))
    return c.actions


@app.post("/v1/studio/inbetween", dependencies=[Depends(auth)])
async def st_inbetween(body: dict):
    try:
        return studio.inbetween(_acts(body, "pose_a"), _acts(body, "pose_b"), int(body.get("n", 3)), str(body.get("ease", "ease")))
    except ValueError as e:
        raise HTTPException(400, str(e))


@app.post("/v1/studio/continuity", dependencies=[Depends(auth)])
async def st_continuity(body: dict):
    return studio.continuity(_acts(body), float(body.get("move_limit", 180)), body.get("allowed") or None)


@app.post("/v1/studio/estimate", dependencies=[Depends(auth)])
async def st_estimate(body: dict):
    return studio.production_estimate(body.get("shots") or [], int(body.get("fps", 12)), int(body.get("on", 2)))


@app.post("/v1/studio/camera", dependencies=[Depends(auth)])
async def st_camera(body: dict):
    from app import render as rd
    acts = _acts(body)
    def go():
        fr = rd.render(acts)["frames"]
        n = max(len(fr), int(body.get("hold_frames", 1)))
        fr = (fr * n)[:n] if len(fr) == 1 else fr
        return studio.gif(studio.apply_camera(fr, body.get("keys") or [], acts), int(body.get("ms", 120)))
    return Response(await asyncio.to_thread(go), media_type="image/gif")


@app.post("/v1/studio/replay", dependencies=[Depends(auth)])
async def st_replay(body: dict):
    acts = _acts(body)
    data = await asyncio.to_thread(lambda: studio.gif(studio.replay(acts, int(body.get("every", 1))), int(body.get("ms", 90)), 8))
    return Response(data, media_type="image/gif")


def _mem() -> pmem.ProjectMemory:
    return pmem.ProjectMemory()


@app.get("/v1/projects/{pid}/memory", dependencies=[Depends(auth)])
async def mem_get(pid: str):
    try:
        return _mem().get(pid)
    except ValueError as e:
        raise HTTPException(400, str(e))


@app.post("/v1/projects/{pid}/memory", dependencies=[Depends(auth)])
async def mem_add(pid: str, body: dict):
    try:
        r = _mem().add(pid, str(body.get("kind", "")), body.get("item") or {}, bool(body.get("confirmed")), str(body.get("source", "app")))
    except PermissionError as e:
        raise HTTPException(403, str(e))
    except ValueError as e:
        raise HTTPException(400, str(e))
    return {"ok": True, "conflicts": r["conflicts"], "memory": r["doc"]}


@app.delete("/v1/projects/{pid}/memory/{item_id}", dependencies=[Depends(auth)])
async def mem_del(pid: str, item_id: str):
    if not _mem().remove(pid, item_id):
        raise HTTPException(404, "ما موجود")
    return {"ok": True}


@app.delete("/v1/projects/{pid}/memory", dependencies=[Depends(auth)])
async def mem_clear(pid: str):
    return {"ok": _mem().clear(pid)}


@app.put("/v1/projects/{pid}/style", dependencies=[Depends(auth)])
async def mem_style(pid: str, body: dict):
    sid = body.get("style")
    if sid and sid not in studio.all_styles():
        raise HTTPException(400, "أسلوب غير معروف")
    return _mem().set_style(pid, sid)


@app.post("/v1/jobs/{jid}/approve", dependencies=[Depends(auth)])
async def approve(jid: str, body: dict | None = None):
    """موافقة المستخدم على نتيجة حلقة: تنحفظ مقترحات ذاكرة العالم (بموافقته)، وتنطلق مهمة رسم لكل لقطة بالطابور."""
    body = body or {}
    j = jobs().get(jid)
    if not j:
        raise HTTPException(404, "ما موجودة")
    res = j.view().get("result") or {}
    ap = res.get("approval") or {}
    if not ap.get("needed"):
        raise HTTPException(400, "هذي المهمة ما تحتاج موافقة")
    pid = str(body.get("project_id") or (j.payload or {}).get("project_id") or "default")
    saved = 0; mem = _mem()
    props = ap.get("memory_proposals") or {}
    if body.get("save_memory", True) and isinstance(props, dict):
        for kind in ("places", "relations", "facts"):
            for it in (props.get(kind) or [])[:20]:
                if isinstance(it, dict) and it:
                    mem.add(pid, kind, it, confirmed=True, source=f"episode:{jid}"); saved += 1
    shots = (ap.get("production") or {}).get("per_shot") or []
    started = []
    if body.get("start", True):
        from app.graph import episode_shots
        src = episode_shots(res.get("outputs") or {})
        for i, s in enumerate(src[: int(body.get("max_shots", 6))]):
            msg = f"ارسم اللقطة {s.get('n', i + 1)}: {s.get('action', '')} — {s.get('camera', s.get('size', ''))}، {s.get('background', '')}"
            started.append(jobs().submit({"message": msg, "task_type": "scene", "project_id": pid, "style": body.get("style")}).id)
    return {"ok": True, "memory_saved": saved, "shots": len(shots), "jobs": started}


@app.get("/v1/specialists", dependencies=[Depends(auth)])
async def specialists_list():
    return {"specialists": specialists.registry(), "resources": specialists.resources()}


@app.post("/v1/specialists/{sid}/test", dependencies=[Depends(auth)])
async def specialists_test(sid: str):
    try:
        return await asyncio.to_thread(specialists.self_test, sid)
    except KeyError:
        raise HTTPException(404, "ما موجود")


# ───────────────── استوديو البكسل (Pixel Art Studio) ─────────────────
# كل النتائج مستند «shakhbat.pixel.v1» بخلايا حقيقية وطبقات وإطارات، ينفتح بغرفة البكسل بالتطبيق وينعدل خلية بخلية.

def _pixel_result(doc, say: str, extra: dict | None = None, inspect_ref=None) -> dict:
    import base64 as b64
    from app import pixel as PX
    rep = PX.inspect(doc, inspect_ref)
    return {"kind": "pixel", "status": "completed", "reply": say, "pixel": doc.to_json(), "inspect": rep,
            "preview_png": b64.b64encode(PX.png(doc, 0, bg="#FFFFFF")).decode(),
            "preview_gif": b64.b64encode(PX.gif(doc)).decode() if len(doc.frames) > 1 else None, **(extra or {})}


def _pixel_job(tool: str, title: str, res: dict):
    return jobs().done({"message": title, "source": "app", "tool": tool, "task_type": "pixel"},
                       {**res, "steps": [{"agent": tool, "name_ar": title, "ok": True, "ms": 0, "provider": "local-tool"}],
                        "meeting": [{"agent": "pixel_inspector", "name_ar": "مفتش البكسل", "text": f"النتيجة {res['inspect']['score']:.0%}"}]})


@app.post("/v1/pixel/reference", dependencies=[Depends(auth)])
async def pixel_reference(request: Request, size: int = 32, colors: int = 12, as_job: bool = False):
    """صورة مرجعية ← رسم بكسل. إذا المرجع أصلاً بكسل/موزاييك (ورق مربعات): نقرا خلاياه كما هي."""
    from PIL import Image
    from app import pixel as PX
    data = await _body(request, ("image/", "application/octet-stream"))
    try:
        img = Image.open(io.BytesIO(data)); img.load()
    except Exception:  # noqa: BLE001
        raise HTTPException(400, "ما كدرت أقرا الصورة")
    doc, meta = await asyncio.to_thread(specialists.guarded, "pixel_reference", PX.reference_to_doc, img, max(8, min(128, size)), max(2, min(32, colors)))
    say = (f"قريت المرجع خلية بخلية: شبكة {doc.w}×{doc.h} (المربع {meta['cell_px'][0]} بكسل)" if meta["mode"] == "grid"
           else f"بكسلت المرجع على شبكة {doc.w}×{doc.h} بـ{len(doc.palette)} لون") + "، وكل خلية تنعدل."
    r = _pixel_result(doc, say, {"meta": meta})
    if as_job:
        r["job_id"] = _pixel_job("pixel_reference", "مرجع ← بكسل", r).id
    return r


@app.post("/v1/pixel/video", dependencies=[Depends(auth)])
async def pixel_video(request: Request, size: int = 48, colors: int = 12, frames: int = 10, fps: int = 8, in_place: bool = True, as_job: bool = False):
    """فيديو مرجعي (مصور أو من النت) ← تحريك بكسل: فصل الشي المتحرك عن الخلفية، لوحة مشتركة، تثبيت القاعدة، إطار بإطار."""
    from app import pixel as PX
    data = await _body(request, ("video/", "application/octet-stream"))
    try:
        doc, meta = await asyncio.to_thread(specialists.guarded, "pixel_video", PX.video_to_doc, data, max(16, min(128, size)),
                                            max(2, min(32, colors)), max(2, min(24, frames)), max(2, min(24, fps)), in_place)
    except ValueError as e:
        raise HTTPException(400, str(e))
    say = f"حللت الفيديو ({meta['duration']} ث) وطلعت {len(doc.frames)} إطار بكسل {doc.w}×{doc.h} بنفس الحركة. كل إطار ينعدل."
    r = _pixel_result(doc, say, {"meta": meta})
    if as_job:
        r["job_id"] = _pixel_job("pixel_video", "فيديو ← بكسل", r).id
    return r


@app.post("/v1/pixel/inspect", dependencies=[Depends(auth)])
async def pixel_inspect(body: dict):
    from app import pixel as PX
    doc = PX.PixelDoc.from_json(body.get("doc") or {})
    ref = PX.PixelDoc.from_json(body["ref"]) if isinstance(body.get("ref"), dict) else None
    return PX.inspect(doc, ref)


@app.post("/v1/pixel/render", dependencies=[Depends(auth)])
async def pixel_render(body: dict):
    """تصدير: png (إطار)، gif، sheet (ورقة إطارات + بياناتها)، mp4 (فيديو بالحلقة لحد المدة)."""
    from app import pixel as PX
    doc = PX.PixelDoc.from_json(body.get("doc") or {})
    if not doc.frames:
        raise HTTPException(400, "المستند بدون إطارات")
    fmt = str(body.get("format", "png"))
    if fmt == "png":
        return Response(PX.png(doc, int(body.get("frame", 0)), body.get("scale"), bool(body.get("grid")), body.get("bg")), media_type="image/png")
    if fmt == "gif":
        return Response(await asyncio.to_thread(PX.gif, doc, body.get("scale")), media_type="image/gif")
    if fmt == "sheet":
        import base64 as b64
        png_b, meta = PX.sprite_sheet(doc, int(body.get("scale", 1)), body.get("cols"))
        return {"png_b64": b64.b64encode(png_b).decode(), "meta": meta}
    if fmt == "mp4":
        try:
            data = await asyncio.to_thread(specialists.guarded, "pixel_mp4", PX.mp4, doc, float(body.get("seconds", 4)), int(body.get("size", 720)))
        except RuntimeError as e:
            raise HTTPException(500, str(e)[:300])
        if body.get("b64"):
            import base64 as b64
            return {"data_b64": b64.b64encode(data).decode(), "mime": "video/mp4"}
        return Response(data, media_type="video/mp4")
    raise HTTPException(400, "الصيغة: png أو gif أو sheet أو mp4")


@app.post("/v1/media/video-cartoon", dependencies=[Depends(auth)])
async def media_video_cartoon(request: Request, frames: int = 8, colors: int = 10, style: str = "episode_ref", as_job: bool = False, mode: str = "cartoon"):
    """فيديو مرجعي ← تحريك كرتوني بمحرك الرسم الرئيسي (غير البكسل): كل إطار يتحول لطبقات كرتون، إطار بإطار (frame_new)."""
    from app import pixel as PX
    data = await _body(request, ("video/", "application/octet-stream"))
    try:
        ims, dur = await asyncio.to_thread(PX.video_frames, data, max(2, min(12, frames)), 6.0, 520)
    except ValueError as e:
        raise HTTPException(400, str(e))
    if mode not in studio.PHOTO_MODES:
        raise HTTPException(400, f"أسلوب «{mode}» مو موجود؛ المتوفر: {', '.join(studio.PHOTO_MODES)}")

    def work():
        acts, layers = [], set()
        for i, im in enumerate(ims):
            b = io.BytesIO(); im.convert("RGB").save(b, "PNG")
            r = studio.photo_to_cartoon(b.getvalue(), colors, style, max_shapes=70, mode=mode)
            if i > 0:
                acts.append({"t": "frame_new"})
            acts += [a for a in r["actions"] if a.get("t") != "detail_lines"][:250]
            layers |= set(r["stats"]["layers"])
        return acts, sorted(layers)
    acts, layers = await asyncio.to_thread(specialists.guarded, "video_cartoon", work)
    say = f"حولت الفيديو ({dur:.1f} ث) لـ{len(ims)} إطار {studio.PHOTO_MODES[mode]} بطبقات ({', '.join(layers)}). كل إطار ينعدل بالاستوديو."
    r = {"actions": acts, "frames": len(ims), "layers": layers, "say": say}
    if as_job:
        r["job_id"] = _tool_job("video_cartoon", "فيديو ← كرتون", say, acts).id
    return r


# ===== مركّب الموشن غرافيك (نموذج تركيب مستوحى من HyperFrames، منفذ بـ PIL + ffmpeg) =====
@app.post("/v1/motion/render", dependencies=[Depends(auth)])
async def motion_render(body: dict):
    """تركيب shakhbat.motion.v1 ← MP4 (أو PNG لإطار واحد مع preview_t)."""
    from app import motion
    comp = body.get("comp") or {}
    try:
        if body.get("preview_t") is not None:
            return Response(await asyncio.to_thread(motion.preview_png, comp, float(body["preview_t"])), media_type="image/png")
        data = await asyncio.to_thread(specialists.guarded, "motion_mp4", motion.render_mp4, comp)
    except (ValueError, KeyError) as e:
        raise HTTPException(400, str(e)[:300])
    except RuntimeError as e:
        raise HTTPException(500, str(e)[:300])
    if body.get("b64"):
        import base64 as b64
        return {"data_b64": b64.b64encode(data).decode(), "mime": "video/mp4"}
    return Response(data, media_type="video/mp4")


@app.post("/v1/motion/title", dependencies=[Depends(auth)])
async def motion_title(body: dict):
    """قالب عنوان جاهز (عنوان + سطر + رسمة بكسل تنط) يرجع التركيب نفسه حتى ينعدل بعدين."""
    from app import motion
    return motion.title_card(str(body.get("title", "شخبط"))[:80], str(body.get("subtitle", ""))[:120], body.get("pixel"),
                             float(min(20, max(1, body.get("seconds", 4)))), int(body.get("w", 1280)), int(body.get("h", 720)))


# ===== غرفة الفيزياء (محرك XPBD/PBF على المعالج؛ خوارزميات مدروسة من PhysStudio Apache-2.0، بدون نسخ كود) =====
from app.physics import agent as phys_agent  # noqa: E402
from app.physics import presets as phys_presets  # noqa: E402
from app.physics import service as phys  # noqa: E402
from app.physics.sim import default_scene as phys_default_scene  # noqa: E402
from app.physics.systems import MATERIALS as PHYS_MATERIALS  # noqa: E402

PHYS_OUT = {"mp4", "gif", "png", "motion", "bones", "frames"}


def _phys_want(body: dict, default=("mp4",)) -> list[str]:
    w = body.get("output") or list(default)
    w = [w] if isinstance(w, str) else w
    bad = [x for x in w if x not in PHYS_OUT]
    if bad:
        raise HTTPException(400, f"مخرج مو معروف: {bad}")
    return list(w)


async def _phys_run(scene: dict, body: dict, want: list[str]) -> dict:
    try:
        sim = await asyncio.to_thread(specialists.guarded, "physics", phys.run, scene, settings.data_dir)
        out = await asyncio.to_thread(phys.outputs, sim, want, body.get("scale"), body.get("debug"), int(body.get("frame", -1)))
    except TimeoutError as e:
        raise HTTPException(504, str(e))
    except (ValueError, KeyError) as e:
        raise HTTPException(400, str(e)[:300])
    r = {**phys.summary(sim), **out, "scene": sim.scene}
    if "frames" in want and body.get("as_job"):
        say = f"حولت محاكاة الفيزياء لـ{sum(1 for a in out['actions'] if a['t'] == 'frame_new') + 1} إطار رسم بطبقة لكل جسم. كل إطار ينعدل بالاستوديو."
        r["job_id"] = _tool_job("physics_frames", "فيزياء ← إطارات", say, out["actions"]).id
    return r


@app.get("/v1/physics/systems", dependencies=[Depends(auth)])
async def physics_systems():
    return {"systems": phys_presets.listing(), "materials": {k: v["ar"] for k, v in PHYS_MATERIALS.items()},
            "outputs": sorted(PHYS_OUT), "limits": {"objects": 12, "seconds": 12, "preview": {"fps": 15, "seconds": 6}}}


@app.get("/v1/physics/preset/{sid}", dependencies=[Depends(auth)])
async def physics_preset(sid: str):
    try:
        return phys_presets.preset(sid)
    except KeyError:
        raise HTTPException(404, "نظام مو معروف")


@app.post("/v1/physics/simulate", dependencies=[Depends(auth)])
async def physics_simulate(body: dict):
    """{scene | preset, quality: preview|full, output: [mp4,gif,png,motion,bones,frames], debug, scale, as_job}"""
    try:
        scene = phys.prepare(body.get("scene"), body.get("preset"), body.get("quality"))
    except (ValueError, KeyError) as e:
        raise HTTPException(400, str(e)[:300])
    return await _phys_run(scene, body, _phys_want(body))


@app.post("/v1/physics/resume", dependencies=[Depends(auth)])
async def physics_resume(body: dict):
    """يكمل محاكاة محفوظة من الكاش: {sim_id, frame?, extra_seconds, output}"""
    want = _phys_want(body)
    try:
        sim = await asyncio.to_thread(specialists.guarded, "physics", phys.resume, str(body.get("sim_id", "")), body.get("frame"),
                                      float(body.get("extra_seconds", 2)), settings.data_dir)
        out = await asyncio.to_thread(phys.outputs, sim, want, body.get("scale"), body.get("debug"))
    except FileNotFoundError:
        raise HTTPException(404, "المحاكاة مو موجودة بالكاش")
    except (ValueError, KeyError, TimeoutError) as e:
        raise HTTPException(400, str(e)[:300])
    return {**phys.summary(sim), **out, "resumed": True}


@app.post("/v1/physics/export", dependencies=[Depends(auth)])
async def physics_export(body: dict):
    """تصدير محاكاة محفوظة: {sim_id, output: [...], as_job (للإطارات ← الاستوديو)}"""
    want = _phys_want(body, ("motion",))
    try:
        sim = await asyncio.to_thread(phys.load, str(body.get("sim_id", "")), settings.data_dir)
        out = await asyncio.to_thread(phys.outputs, sim, want, body.get("scale"), body.get("debug"), int(body.get("frame", -1)))
    except FileNotFoundError:
        raise HTTPException(404, "المحاكاة مو موجودة بالكاش")
    except ValueError as e:
        raise HTTPException(400, str(e)[:300])
    r = {**phys.summary(sim), **out}
    if "frames" in want and body.get("as_job"):
        r["job_id"] = _tool_job("physics_frames", "فيزياء ← إطارات", "إطارات الفيزياء بطبقة لكل جسم، تنعدل بالاستوديو.", out["actions"]).id
    return r


@app.post("/v1/physics/chat", dependencies=[Depends(auth)])
async def physics_chat(body: dict):
    """دردشة الغرفة: {session, text, run (افتراضي true), output, quality}. undo: {"session", "undo": true}"""
    sess = phys_agent.session(str(body.get("session") or "default")[:64])
    if body.get("undo"):
        scene = phys_agent.undo(sess)
        if scene is None:
            raise HTTPException(400, "ماكو شي نتراجع عنه")
        say, ops, by = "رجعت خطوة لورا.", [], "undo"
    elif body.get("preset") or body.get("ops"):
        # أدوات الغرفة بالتطبيق (اختيار نظام، منزلقات الهوا والجاذبية، المواد...) ترسل أوامر منظمة مباشرة
        ops = ([{"op": "preset", "id": str(body["preset"])}] if body.get("preset") else []) + [o for o in (body.get("ops") or []) if isinstance(o, dict)][:20]
        try:
            scene, notes = phys_agent.apply_all(sess.scene or phys_default_scene(), ops)
        except (ValueError, KeyError) as e:
            return {"ok": False, "say": f"أمر مرفوض: {e}", "scene": sess.scene}
        say, by = "، ".join(notes) or "تم", "ui"
        phys_agent.push(sess, scene)
        sess.log.append({"t": int(time.time()), "text": "", "ops": ops, "by": by})
    else:
        text = str(body.get("text", "")).strip()[:600]
        if not text:
            raise HTTPException(400, "النص فارغ")
        try:
            r = await phys_agent.interpret(text, sess.scene, STATE.get("client"))
        except ValueError as e:
            return {"ok": False, "say": str(e), "scene": sess.scene}
        except Exception as e:  # النموذج فشل: نرجع رسالة واضحة بدل 500
            return {"ok": False, "say": f"ما قدرت أفهمها بالقواعد والنموذج ما رد ({type(e).__name__}). جرب صياغة أبسط.", "scene": sess.scene}
        scene, say, ops, by = r["scene"], r["say"], r["ops"], r["by"]
        phys_agent.push(sess, scene)
        sess.log.append({"t": int(time.time()), "text": text, "ops": ops, "by": by})
        del sess.log[:-50]
    res = {"ok": True, "say": say, "ops": ops, "by": by, "scene": scene, "undo_depth": len(sess.history) - 1}
    if body.get("run", True):
        scene2 = phys.prepare(scene, None, body.get("quality"))
        sim = await _phys_run(scene2, body, _phys_want(body))
        sess.last_sim = sim["sim_id"]
        res.update({k: v for k, v in sim.items() if k != "scene"})
    return res


# ===== غرفة أصول الألعاب (أدوات حسابية؛ أجزاء مكيّفة من GameAssetStudio MIT، التفاصيل بـ app/gameassets.py) =====
from app import gameassets as GA  # noqa: E402


def _b64png(im) -> str:
    import base64
    return base64.b64encode(GA.png_bytes(im)).decode()


async def _image(request: Request):
    from PIL import Image
    data = await _body(request, ("image/", "application/octet-stream"))
    try:
        im = Image.open(io.BytesIO(data)); im.load(); return im
    except Exception:  # noqa: BLE001
        raise HTTPException(400, "ما كدرت أقرا الصورة")


@app.post("/v1/assets/autotile", dependencies=[Depends(auth)])
async def assets_autotile(request: Request, ts: int = 32, rim: str = ""):
    """بلاطة مادة وحدة ← أطلس 47 بلاطة (حواف وزوايا) + خريطة القناع ← مكان البلاطة."""
    im = await _image(request)
    rim_c = GA._hex(rim)[:3] if rim else None
    atlas, meta = await asyncio.to_thread(specialists.guarded, "autotile47", GA.autotile47, im, max(8, min(128, ts)), rim_c)
    return {"atlas_png_b64": _b64png(atlas), "meta": meta, "say": f"سويت أطلس 47 بلاطة ({meta['columns']}×{meta['rows']}) بحجم {meta['tile_size']} بكسل."}


@app.post("/v1/assets/normal", dependencies=[Depends(auth)])
async def assets_normal(request: Request, strength: float = 1.0, tile: bool = False, invert_y: bool = False):
    """رسمة ← خريطة عمودية (إضاءة 2D) + خريطة ارتفاع + معاينة مضاءة."""
    im = await _image(request)
    if im.width * im.height > 2048 * 2048:
        raise HTTPException(413, "الصورة كبيرة (الحد 2048×2048)")
    nmap, hmap = await asyncio.to_thread(specialists.guarded, "normal_map", GA.normal_map, im, max(0.1, min(4.0, strength)), tile, invert_y)
    lit = await asyncio.to_thread(GA.lit_preview, im, nmap)
    return {"normal_png_b64": _b64png(nmap), "height_png_b64": _b64png(hmap), "lit_png_b64": _b64png(lit),
            "say": "طلعت الخريطة العمودية والارتفاع؛ تنفع للإضاءة الديناميكية بـGodot/Unity."}


@app.post("/v1/assets/atlas", dependencies=[Depends(auth)])
async def assets_atlas(body: dict):
    """{images: [{name, data_b64}], padding, trim} ← أطلس واحد + JSON بصيغة TexturePacker."""
    import base64
    from PIL import Image
    imgs = []
    for k, it in enumerate((body.get("images") or [])[:200]):
        try:
            im = Image.open(io.BytesIO(base64.b64decode(str(it.get("data_b64", ""))))); im.load()
        except Exception:  # noqa: BLE001
            raise HTTPException(400, f"الصورة رقم {k + 1} ما انقرت")
        imgs.append((str(it.get("name") or f"sprite_{k}")[:80], im))
    if not imgs:
        raise HTTPException(400, "ماكو صور")
    try:
        atlas, meta = await asyncio.to_thread(specialists.guarded, "atlas", GA.pack_atlas, imgs, 2048, int(body.get("padding", 2)), bool(body.get("trim", True)))
    except ValueError as e:
        raise HTTPException(400, str(e))
    return {"atlas_png_b64": _b64png(atlas), "meta": meta}


@app.post("/v1/assets/pixel-export", dependencies=[Depends(auth)])
async def assets_pixel_export(body: dict):
    """مستند بكسل ← ورقة إطارات + Aseprite JSON + Godot SpriteFrames (.tres)."""
    try:
        frames, ms, name, fps = await asyncio.to_thread(GA.pixel_frames, body.get("doc") or {})
    except (KeyError, ValueError, TypeError) as e:
        raise HTTPException(400, f"مستند بكسل غير صالح: {str(e)[:200]}")
    safe = "".join(c for c in name if c.isalnum() or c in "_-") or "sprite"
    sheet, ase = GA.aseprite_sheet(frames, safe, ms)
    w, h = frames[0].size
    tres = GA.godot_spriteframes(safe, w, h, len(frames), round(1000 / max(1, sum(ms) / len(ms)), 2))
    return {"name": safe, "sheet_png_b64": _b64png(sheet), "aseprite": ase, "godot_tres": tres, "frames": len(frames), "size": [w, h]}


if __name__ == "__main__":
    import logging
    logging.basicConfig(level=logging.INFO, format="%(levelname).1s %(name)s %(message)s")
    import uvicorn
    uvicorn.run(app, host=settings.host, port=settings.port, workers=1, log_level="warning")
