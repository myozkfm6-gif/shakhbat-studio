"""العقل المشترك: عميل نموذج واحد لكل الوكلاء الـ13.

ماكو نموذج لكل وكيل: كل وكيل يرسل طلبه لنفس العميل، والعميل يدير:
- اتصالات مُعاد استخدامها (Connection Pool عبر httpx.AsyncClient واحد)
- حد التوازي (Semaphore) وحد المعدل لكل مزود (فاصل أدنى بين الطلبات)
- مهلة وإعادة محاولة بتباطؤ (429/5xx/انقطاع) للمزود الأخير فقط؛ غيره يرتاح دقيقة والطلب يروح فوراً للبديل
- نماذج Kilo المجانية تتناوب على الطلبات، وتخطي مزود خطؤه دائم (400/401/403/404) 10 دقايق
- احتياط: إذا المزود الأول فشل، نفس الطلب يروح للي بعده (نفس الترتيب لكل الوكلاء)
- حدود التوكنات وسجل استهلاك لكل وكيل (طلبات، زمن، توكنات، أخطاء)
- الإلغاء: الطلب يمشي داخل مهمة asyncio؛ إلغاء المهمة يقطع الاتصال فوراً
المفاتيح تنقرى من ملفات السيرفر ولا تنطبع بالسجلات (mask).
"""
from __future__ import annotations

import asyncio
import json
import re
import time
from collections import defaultdict
from dataclasses import dataclass, field
from typing import Awaitable, Callable

import httpx
import logging

from app.config import read_secret, settings

log = logging.getLogger("shakhbat.agents")
# نماذج «تفكر» مخفي: بدون هذي الإعدادات تصرف كل التوكنات بالتفكير وترجع رد فاضي (مقاس بـkilo-probe)
MODEL_EXTRA = {
    "nvidia/nemotron-3.5-super-vl:free": {"reasoning": {"enabled": False}},   # 14 ث فاضي ← 3 ث JSON
    "z-ai/glm-5.3:free": {"reasoning": {"max_tokens": 200}},                   # التفكير إجباري؛ نحدده ← 4.5 ث
    "nvidia/nemotron-3-ultra-550b-a55b:free": {"reasoning": {"max_tokens": 300}},
}
UA = "ShakhbatStudio/1.0 (agents)"   # Cloudflare عند بندق يرفض عميل بايثون الافتراضي


@dataclass
class Provider:
    id: str
    base: str
    model: str
    protocol: str = "chat"          # chat | responses
    key: str = ""
    min_interval: float = 0.0
    extra: dict = field(default_factory=dict)
    group: str = ""                 # نماذج نفس المزود تتناوب على الطلبات
    timeout: float = 0.0            # 0 = model_timeout_seconds


class ModelError(Exception):
    def __init__(self, msg: str, status: int = 0, provider: str = ""):
        super().__init__(msg); self.status = status; self.provider = provider


def mask(s: str) -> str:
    s = re.sub(r"(sk|shk|gsk|key)[-_][A-Za-z0-9_\-]{8,}", r"\1-***", s)
    return re.sub(r"Bearer\s+\S+", "Bearer ***", s)


def build_providers() -> list[Provider]:
    out: list[Provider] = []
    if settings.openai_base_url and settings.model_name:
        out.append(Provider("custom", settings.openai_base_url.rstrip("/"), settings.model_name, "chat", settings.openai_api_key))
    known = {
        "bunduq": lambda: Provider("bunduq", "https://jarvisai.to/v1", settings.agent_model_bunduq, "responses", read_secret("jarvis.key")),
        "kilo": lambda: [Provider("kilo" if i == 0 else f"kilo{i + 1}", "https://ai-gateway.kilo.ai/api/v1", m, "chat", read_secret("kilo.key"),
                                  group="kilo", timeout=settings.kilo_timeout_seconds, extra=dict(MODEL_EXTRA.get(m, {})))
                         for i, m in enumerate(dict.fromkeys([settings.agent_model_kilo] + [x.strip() for x in settings.agent_models_kilo.split(",") if x.strip()]))],
        "local": lambda: Provider("local", settings.gateway_url + "/v1", settings.agent_model_local, "chat", read_secret("api.key"),
                                  extra={"rag": False, "enable_thinking": False}),
    }
    for pid in [p.strip() for p in settings.agent_providers.split(",") if p.strip()]:
        if pid in known:
            p = known[pid]()
            if isinstance(p, list):
                out.extend(p); continue
            if pid == "bunduq" and not p.key:
                continue   # بدون مفتاح ما يشتغل
            out.append(p)
    return out


@dataclass
class Usage:
    calls: int = 0
    failures: int = 0
    ms: int = 0
    tokens_in: int = 0
    tokens_out: int = 0
    estimated: int = 0   # كم مرة التوكنات تقديرية (المزود ما رجعها)

    def as_dict(self):
        return self.__dict__.copy()


Fake = Callable[[str, list[dict], str, int], Awaitable[str]]


class ModelClient:
    def __init__(self, providers: list[Provider] | None = None, fake: Fake | None = None):
        self.providers = providers if providers is not None else build_providers()
        self.fake = fake   # للاختبارات البنيوية فقط (Mock): ما يثبت الاتصال بنموذج حقيقي
        self.gate = asyncio.Semaphore(max(1, settings.max_model_concurrency))
        self.usage: dict[str, Usage] = defaultdict(Usage)
        self.provider_usage: dict[str, Usage] = defaultdict(Usage)
        self.benched: dict[str, float] = {}
        self._last: dict[str, float] = {}
        self._rr = 0
        self._locks: dict[str, asyncio.Lock] = defaultdict(asyncio.Lock)
        self._http: httpx.AsyncClient | None = None

    @property
    def http(self) -> httpx.AsyncClient:
        if self._http is None or self._http.is_closed:
            self._http = httpx.AsyncClient(
                limits=httpx.Limits(max_connections=8, max_keepalive_connections=4),
                timeout=httpx.Timeout(settings.model_timeout_seconds, connect=15),
                headers={"User-Agent": UA})
        return self._http

    async def close(self):
        if self._http is not None:
            await self._http.aclose()

    def describe(self) -> list[dict]:
        now = time.time()
        return [{"id": p.id, "model": p.model, "protocol": p.protocol, "has_key": bool(p.key),
                 "benched_seconds": max(0, int(self.benched.get(p.id, 0) - now))} for p in self.providers]

    async def complete(self, agent: str, system: str, messages: list[dict], max_tokens: int | None = None,
                       temperature: float = 0.3, on_delta: Callable[[str], None] | None = None) -> tuple[str, str]:
        """يرجع (النص، معرف المزود). messages: [{"role","content"}]."""
        max_tokens = max_tokens or settings.max_tokens_default
        t0 = time.monotonic()
        u = self.usage[agent]
        if self.fake is not None:
            async with self.gate:
                text = await self.fake(system, messages, agent, max_tokens)
            u.calls += 1; u.ms += int((time.monotonic() - t0) * 1000); u.tokens_out += len(text) // 3; u.estimated += 1
            return text, "fake"
        if not self.providers:
            raise ModelError("ماكو مزود نموذج مضبوط على السيرفر (agents.env)")
        order = self._order()
        if agent in {a.strip() for a in settings.heavy_agents.split(",")}:
            light = {m.strip() for m in settings.light_models.split(",") if m.strip()}
            order = [p for p in order if p.model not in light] or order
        last: Exception | None = None
        for idx, p in enumerate(order):
            final = idx == len(order) - 1
            for attempt in range(settings.model_retries + 1):
                try:
                    async with self.gate:
                        await self._pace(p)
                        text, tin, tout = await self._call(p, system, messages, max_tokens, temperature, on_delta)
                    if not text.strip():
                        raise ModelError("رد فارغ من المزود", 0, p.id)
                    ms = int((time.monotonic() - t0) * 1000)
                    for us in (u, self.provider_usage[p.id]):
                        us.calls += 1; us.ms += ms
                        us.tokens_in += tin or sum(len(str(m.get("content", ""))) for m in messages) // 3
                        us.tokens_out += tout or len(text) // 3
                        if not tout: us.estimated += 1
                    return text, p.id
                except asyncio.CancelledError:
                    raise
                except Exception as e:  # noqa: BLE001
                    last = e
                    u.failures += 1; self.provider_usage[p.id].failures += 1
                    status = getattr(e, "status", 0)
                    log.warning("model fail agent=%s provider=%s model=%s status=%s %s", agent, p.id, p.model, status,
                                mask(f"{type(e).__name__}: {e}")[:220])
                    if status in (400, 401, 403, 404):
                        self.benched[p.id] = time.time() + 600
                        break
                    if "PROMOTION_MODEL_LIMIT_REACHED" in str(e) and p.group:
                        # حد الاستخدام بدون حساب خلص لكل نماذج المجموعة: نركنها كلها ربع ساعة بدل ما نجربها وحدة وحدة
                        for q in self.providers:
                            if q.group == p.group:
                                self.benched[q.id] = time.time() + 900
                        break
                    if not final:
                        # عندنا بديل: ما ننتظر. هذا النموذج يرتاح شوية والطلب يروح فوراً للي بعده
                        self.benched[p.id] = time.time() + settings.cooldown_seconds
                        break
                    if attempt < settings.model_retries:
                        await asyncio.sleep(min(20, 2 * (2 ** attempt)) if status == 429 else 1.5 * (attempt + 1))
        raise ModelError(mask(f"كل المزودات فشلت: {last}"), getattr(last, "status", 0))

    def _order(self) -> list[Provider]:
        """المزودات الجاهزة بالترتيب، ونماذج نفس المجموعة تتناوب (كل طلب يبدأ من نموذج غير)."""
        now = time.time()
        order = [p for p in self.providers if self.benched.get(p.id, 0) < now] or list(self.providers)
        self._rr += 1
        out: list[Provider] = []
        for p in order:
            if p.group and any(q.group == p.group for q in out):
                continue
            if p.group:
                g = [q for q in order if q.group == p.group]
                k = self._rr % len(g)
                out.extend(g[k:] + g[:k])
            else:
                out.append(p)
        return out

    async def _pace(self, p: Provider):
        if p.min_interval <= 0:
            return
        async with self._locks[p.id]:
            wait = self._last.get(p.id, 0) + p.min_interval - time.monotonic()
            if wait > 0:
                await asyncio.sleep(wait)
            self._last[p.id] = time.monotonic()

    async def _call(self, p, system, messages, max_tokens, temperature, on_delta):
        h = {"Content-Type": "application/json"}
        if p.key:
            h["Authorization"] = "Bearer " + p.key
        if p.protocol == "responses":
            body = {"model": p.model, "instructions": system, "max_output_tokens": max_tokens, "stream": True,
                    "input": [{"role": m["role"], "content": [{"type": "input_text" if m["role"] != "assistant" else "output_text", "text": str(m["content"])}]} for m in messages]}
            h["Accept"] = "text/event-stream"
            out = []; tin = tout = 0
            async with self.http.stream("POST", p.base + "/responses", json=body, headers=h) as r:
                if r.status_code >= 400:
                    raise ModelError(mask(f"{p.id} HTTP {r.status_code}: {(await r.aread())[:200]!r}"), r.status_code, p.id)
                async for line in r.aiter_lines():
                    if not line.startswith("data:"):
                        continue
                    d = line[5:].strip()
                    if not d or d == "[DONE]":
                        continue
                    try: o = json.loads(d)
                    except json.JSONDecodeError: continue
                    t = o.get("type", "")
                    if t == "response.output_text.delta":
                        out.append(o.get("delta", ""))
                        if on_delta: on_delta("".join(out))
                    elif t in ("error", "response.failed"):
                        err = (o.get("error") or o.get("response", {}).get("error") or {})
                        raise ModelError(mask(f"{p.id}: {err.get('message', t)}"), 502, p.id)
                    elif t == "response.completed":
                        us = (o.get("response") or {}).get("usage") or {}
                        tin, tout = us.get("input_tokens", 0), us.get("output_tokens", 0)
            return "".join(out), tin, tout
        body = {"model": p.model, "max_tokens": max_tokens, "temperature": temperature,
                "messages": [{"role": "system", "content": system}] + messages, **p.extra}
        r = await self.http.post(p.base + "/chat/completions", json=body, headers=h,
                                 timeout=httpx.Timeout(p.timeout or settings.model_timeout_seconds, connect=15))
        if r.status_code >= 400:
            raise ModelError(mask(f"{p.id} HTTP {r.status_code}: {r.text[:200]}"), r.status_code, p.id)
        o = r.json()
        msg = ((o.get("choices") or [{}])[0].get("message") or {})
        text = msg.get("content") or ""
        us = o.get("usage") or {}
        if on_delta and text: on_delta(text)
        return text, us.get("prompt_tokens", 0), us.get("completion_tokens", 0)
