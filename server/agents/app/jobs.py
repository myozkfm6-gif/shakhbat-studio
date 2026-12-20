"""مدير مهام الفريق: طابور محدود، حد مهام متزامنة، حالة كل مهمة، سجل أحداث، بث مباشر (SSE)، إلغاء، ومهلة.
السجل ينحفظ سطر لكل مهمة بـdata_dir/jobs.jsonl (بدون مفاتيح) للمراجعة وللبوت.
"""
from __future__ import annotations

import asyncio
import json
import time
import uuid
from collections import OrderedDict
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from app.config import settings
from app.graph import run_workflow
from app.model_client import ModelClient, mask


@dataclass
class Job:
    id: str
    payload: dict
    status: str = "queued"           # queued | running | completed | partial | failed | cancelled | timeout
    created: float = field(default_factory=time.time)
    started: float | None = None
    finished: float | None = None
    current_agent: str | None = None
    events: list[dict] = field(default_factory=list)
    result: dict | None = None
    error: str | None = None
    task: asyncio.Task | None = None
    waiters: list[asyncio.Event] = field(default_factory=list)

    def view(self, full: bool = True) -> dict[str, Any]:
        d = {"job_id": self.id, "status": self.status, "current_agent": self.current_agent,
             "created": int(self.created), "started": int(self.started) if self.started else None,
             "ms": int(((self.finished or time.time()) - (self.started or self.created)) * 1000),
             "error": self.error, "events": len(self.events)}
        if full:
            d["stages"] = [e for e in self.events if e.get("type") in ("plan", "plan_update", "agent_start", "agent_done", "revise", "character_saved")]
            d["result"] = self.result
        return d


class JobManager:
    def __init__(self, client: ModelClient):
        self.client = client
        self.jobs: "OrderedDict[str, Job]" = OrderedDict()
        self.slots = asyncio.Semaphore(max(1, settings.max_concurrent_jobs))
        self.log = Path(settings.data_dir) / "jobs.jsonl"
        self.log.parent.mkdir(parents=True, exist_ok=True)

    def active(self) -> int:
        return sum(1 for j in self.jobs.values() if j.status in ("queued", "running"))

    def submit(self, payload: dict) -> Job:
        if self.active() >= settings.max_queue:
            raise OverflowError("الطابور مليان، جرب بعد شوية")
        j = Job(uuid.uuid4().hex[:16], payload)
        self.jobs[j.id] = j
        while len(self.jobs) > 300:
            old_id, old = next(iter(self.jobs.items()))
            if old.status in ("queued", "running"):
                break
            self.jobs.pop(old_id)
        j.task = asyncio.create_task(self._run(j))
        return j

    def done(self, payload: dict, result: dict) -> Job:
        """مهمة جاهزة من أداة حسابية (صورة←كرتون، فيديو←هيكل): التطبيق والبوت يفتحونها بنفس طريق مهام الفريق."""
        j = Job(uuid.uuid4().hex[:16], payload, status="completed", started=time.time(), finished=time.time(), result=result)
        self.jobs[j.id] = j
        self._persist(j)
        return j

    def get(self, jid: str) -> Job | None:
        return self.jobs.get(jid)

    def cancel(self, jid: str) -> bool:
        j = self.jobs.get(jid)
        if not j or j.status not in ("queued", "running"):
            return False
        j.task.cancel()
        return True

    def _emit(self, j: Job, e: dict):
        e = {**e, "t": round(time.time() - j.created, 2)}
        if e.get("type") == "agent_start":
            j.current_agent = e.get("agent")
        if e.get("type") == "agent_progress":
            # تقدم الرسام ينبث بس ما يتخزن كله (آخر واحد بس)
            if j.events and j.events[-1].get("type") == "agent_progress":
                j.events[-1] = e
            else:
                j.events.append(e)
        else:
            j.events.append(e)
        for w in j.waiters:
            w.set()

    async def _run(self, j: Job):
        try:
            async with self.slots:
                j.status = "running"; j.started = time.time()
                self._emit(j, {"type": "started"})
                from app import openbone_agent, pixel_agent, supervisor
                kind = supervisor.classify(str(j.payload.get("message", "")), j.payload.get("task_type") or "auto")
                fn = {"pixel": pixel_agent.run_pixel, "openbone": openbone_agent.run_openbone}.get(kind, run_workflow)
                res = await asyncio.wait_for(fn(j.payload, self.client, lambda e: self._emit(j, e)), settings.job_timeout_seconds)
                j.result = res; j.status = res.get("status") or "completed"
        except asyncio.CancelledError:
            j.status = "cancelled"; j.error = "انلغت"
        except asyncio.TimeoutError:
            j.status = "timeout"; j.error = f"تجاوزت المهلة ({settings.job_timeout_seconds} ث)"
        except Exception as e:  # noqa: BLE001
            j.status = "failed"; j.error = mask(str(e))[:300]
        finally:
            j.finished = time.time(); j.current_agent = None
            self._emit(j, {"type": "end", "status": j.status, "error": j.error})
            self._persist(j)

    def _persist(self, j: Job):
        r = j.result or {}
        line = {"id": j.id, "at": int(j.created), "status": j.status, "ms": j.view(False)["ms"], "kind": r.get("kind"),
                "agents": [(s["agent"], s.get("ok"), s.get("ms"), s.get("provider")) for s in r.get("steps", [])],
                "message": str(j.payload.get("message", ""))[:120], "error": j.error, "source": j.payload.get("source", "api")}
        try:
            with self.log.open("a", encoding="utf-8") as f:
                f.write(json.dumps(line, ensure_ascii=False) + "\n")
        except OSError:
            pass

    async def stream(self, j: Job, start: int = 0):
        """مولّد أحداث: يرجع كل حدث جديد لحد ما تخلص المهمة."""
        i = start
        while True:
            while i < len(j.events):
                yield j.events[i]; i += 1
            if j.status not in ("queued", "running"):
                return
            ev = asyncio.Event(); j.waiters.append(ev)
            try:
                await asyncio.wait_for(ev.wait(), 15)
            except asyncio.TimeoutError:
                yield {"type": "ping"}
            finally:
                j.waiters.remove(ev)
            # تحديث تقدم الرسام بنفس المكان: نعيد إرساله
            if i == len(j.events) and j.events and j.events[-1].get("type") == "agent_progress":
                yield j.events[-1]
