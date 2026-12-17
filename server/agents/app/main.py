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
"""
from __future__ import annotations

import asyncio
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
    if n > settings.max_body_bytes:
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


if __name__ == "__main__":
    import logging
    logging.basicConfig(level=logging.INFO, format="%(levelname).1s %(name)s %(message)s")
    import uvicorn
    uvicorn.run(app, host=settings.host, port=settings.port, workers=1, log_level="warning")
