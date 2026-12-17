"""أدوات الوكلاء. كل وكيل إله قائمة أدوات مسموحة بس (agents.py: tools)، والمشرف يرفض غيرها.
ماكو أداة تنفذ أوامر نظام أو تكتب بملفات المشروع: الكتابة الوحيدة هي ذاكرة الشخصيات داخل data_dir.
"""
from __future__ import annotations

import json
import re
import time
import unicodedata
from pathlib import Path
from typing import Any

import httpx

from app import protocol
from app.config import settings

# قدرات المحرك الحقيقية بالتطبيق (مأخوذة من الكود: AgentProtocol/Sketchbook وrig/Motion.kt وProduction.kt والتصدير)
ENGINE = {
    "drawing_actions": protocol.ENGINE_MAP,
    "canvas": "إحداثيات 0..1000 × 0..1000، y من فوك. كل جزء مسمى = طبقة بإصدارات (revert).",
    "frames": "frame_new / frame_go داخل جزء واحد (إطار بإطار، حَرِّكها). 12 إطار بالثانية تقريباً.",
    "bone_motions": ["blink", "gaze", "breathe", "expression", "wave", "jump", "walk", "nod", "shake", "bounce", "sit", "stand", "fall"],
    "bone_characters": "شخصيات العظام الجاهزة (بندق، لوز...) تتحرك باستوديو العظام بأوامر بالعربي؛ الرسم الحر بالـFBF.",
    "export": ["MP4", "WebM", "PNG sequence", "صورة PNG"],
    "not_supported": ["ألوان متدرجة (gradient) بأمر واحد", "نص مكتوب على اللوحة", "صور جاهزة داخل الرسم", "عظام لرسمة حرة جديدة من الوكيل"],
}


def tool_engine_capabilities() -> dict:
    return ENGINE


async def tool_kb_search(q: str, k: int = 3) -> list[dict]:
    """قاعدة المعرفة الموجودة (كتب الرسم المفهرسة على السيرفر، عبر بوابة RAG). يرجع مقاطع بمصدرها وصفحتها."""
    from app.config import read_secret
    try:
        async with httpx.AsyncClient(timeout=15) as c:
            r = await c.get(settings.gateway_url + "/rag/search", params={"q": q, "k": k},
                            headers={"Authorization": "Bearer " + read_secret("api.key")})
        if r.status_code != 200:
            return []
        return [{"book": h.get("title"), "page": h.get("page"), "topics": h.get("topics", []), "score": h.get("score"),
                 "text": str(h.get("text", ""))[:600]} for h in r.json().get("results", [])]
    except httpx.HTTPError:
        return []


def tool_validate_actions(text: str | dict, kind: str | None = None) -> dict:
    try:
        c = protocol.check(text)
    except protocol.ProtocolError as e:
        return {"ok": False, "error": str(e), "problems": [str(e)]}
    probs = protocol.structure_problems(c, kind)
    return {"ok": not c.rejected and bool(c.actions), "stats": c.stats(), "rejected": c.rejected, "problems": probs, "checked": c}


def _slug(name: str) -> str:
    s = unicodedata.normalize("NFKC", name).strip().lower()
    s = re.sub(r"[^\w\u0600-\u06FF]+", "_", s).strip("_")
    return s[:48] or "unnamed"


class CharacterStore:
    """ذاكرة الشخصيات (Character Bible) على السيرفر: ملف JSON لكل شخصية، ويا سجل الإصدارات المعتمدة."""
    FIELDS = ["name", "face", "eyes", "colors", "outfit", "proportions", "body", "references", "approved_changes", "parts"]

    def __init__(self, root: str | None = None):
        self.root = Path(root or settings.data_dir) / "characters"
        self.root.mkdir(parents=True, exist_ok=True)

    def _path(self, name: str) -> Path:
        p = (self.root / (_slug(name) + ".json")).resolve()
        if self.root.resolve() not in p.parents:   # حماية المسار
            raise ValueError("اسم غير صالح")
        return p

    def get(self, name: str) -> dict | None:
        p = self._path(name)
        if not p.is_file():
            return None
        return json.loads(p.read_text(encoding="utf-8"))

    def list(self) -> list[dict]:
        out = []
        for p in sorted(self.root.glob("*.json")):
            try:
                d = json.loads(p.read_text(encoding="utf-8"))
                out.append({"name": d.get("name"), "version": d.get("version", 1), "updated": d.get("updated")})
            except (OSError, json.JSONDecodeError):
                continue
        return out

    def put(self, bible: dict, note: str = "") -> dict:
        name = str(bible.get("name", "")).strip()
        if not name:
            raise ValueError("الشخصية تحتاج اسم")
        clean = {k: bible[k] for k in self.FIELDS if k in bible}
        old = self.get(name)
        ver = (old or {}).get("version", 0) + 1
        hist = (old or {}).get("history", [])[-19:]
        if old:
            hist.append({"version": old.get("version", 1), "at": old.get("updated"), "data": {k: old.get(k) for k in self.FIELDS if k in old}})
        doc = {**(old or {}), **clean, "version": ver, "updated": int(time.time()), "history": hist}
        if note:
            doc.setdefault("approved_changes", [])
            if isinstance(doc["approved_changes"], list):
                doc["approved_changes"] = (doc["approved_changes"] + [note])[-30:]
        tmp = self._path(name).with_suffix(".tmp")
        tmp.write_text(json.dumps(doc, ensure_ascii=False, indent=1), encoding="utf-8")
        tmp.replace(self._path(name))
        return doc

    def find_in(self, text: str) -> list[dict]:
        found = []
        for p in self.root.glob("*.json"):
            try:
                d = json.loads(p.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError):
                continue
            n = str(d.get("name", ""))
            if len(n) > 1 and n in text:
                found.append(d)
        return found[:3]


def summarize_bible(b: dict[str, Any]) -> str:
    keys = ["name", "face", "eyes", "colors", "outfit", "proportions", "body", "parts", "approved_changes"]
    return json.dumps({k: b[k] for k in keys if k in b}, ensure_ascii=False)[:1400]
