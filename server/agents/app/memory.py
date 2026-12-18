"""ذاكرة المشروع وذاكرة العالم الكرتوني (ملف JSON لكل مشروع على السيرفر).

- facts: حقائق مثبتة عن المشروع (أسلوب، قرارات، شخصيات بالمشروع...)، كل وحدة ويا مصدرها ووقتها.
- places: الأماكن (بيت، شارع، دكان...) ووصفها وموقعها بالخريطة (x,y تقريبية) وشنو يجاورها.
- relations: علاقات الشخصيات (من، علاقة، ويا منو) ومن أي حلقة/لقطة.
- prefs: تفضيلات الفنان — تنحفظ بس من تعديلات أكدها المستخدم (confirmed=True)، ويكدر يشوفها ويعدلها ويمسحها.
- style: معرّف دليل الأسلوب المعتمد للمشروع.
الوكلاء يقرون ملخص الذاكرة بس؛ الكتابة من الواجهات المحمية (موافقة المستخدم)، وكل حقيقة جديدة تنفحص ضد القديمة (تناقض).
"""
from __future__ import annotations

import json
import re
import time
import unicodedata
from pathlib import Path
from typing import Any

from app.config import settings

KINDS = ("facts", "places", "relations", "prefs")
LIMITS = {"facts": 200, "places": 80, "relations": 120, "prefs": 60}


def _slug(s: str) -> str:
    s = unicodedata.normalize("NFKC", str(s)).strip().lower()
    s = re.sub(r"[^\w\u0600-\u06FF]+", "_", s).strip("_")
    return s[:48] or "default"


class ProjectMemory:
    def __init__(self, root: str | None = None):
        self.root = Path(root or settings.data_dir) / "projects"
        self.root.mkdir(parents=True, exist_ok=True)

    def _path(self, pid: str) -> Path:
        p = (self.root / (_slug(pid) + ".json")).resolve()
        if self.root.resolve() not in p.parents:
            raise ValueError("معرّف مشروع غير صالح")
        return p

    def get(self, pid: str) -> dict[str, Any]:
        p = self._path(pid)
        if p.is_file():
            return json.loads(p.read_text(encoding="utf-8"))
        return {"project": pid, "style": None, **{k: [] for k in KINDS}, "updated": None}

    def _save(self, pid: str, doc: dict) -> dict:
        doc["updated"] = int(time.time())
        p = self._path(pid); tmp = p.with_suffix(".tmp")
        tmp.write_text(json.dumps(doc, ensure_ascii=False, indent=1), encoding="utf-8"); tmp.replace(p)
        return doc

    def add(self, pid: str, kind: str, item: dict, confirmed: bool = False, source: str = "") -> dict[str, Any]:
        """يضيف عنصر؛ يرجع {doc, conflicts}. التفضيلات ترفض بدون تأكيد المستخدم."""
        if kind not in KINDS:
            raise ValueError(f"النوع لازم واحد من {KINDS}")
        if kind == "prefs" and not confirmed:
            raise PermissionError("تفضيلات الفنان تنحفظ بس من تعديل أكده المستخدم")
        if not isinstance(item, dict) or not item:
            raise ValueError("العنصر فارغ")
        clean = {str(k)[:40]: (v if isinstance(v, (int, float, bool)) else str(v)[:400]) for k, v in list(item.items())[:12]}
        doc = self.get(pid)
        conflicts = self.conflicts(doc, kind, clean)
        clean.update({"id": f"{kind[0]}{int(time.time() * 1000) % 10**10}", "at": int(time.time()), "source": source[:120], "confirmed": bool(confirmed)})
        doc[kind] = (doc.get(kind, []) + [clean])[-LIMITS[kind]:]
        return {"doc": self._save(pid, doc), "conflicts": conflicts}

    def remove(self, pid: str, item_id: str) -> bool:
        doc = self.get(pid); found = False
        for k in KINDS:
            n = len(doc.get(k, []))
            doc[k] = [x for x in doc.get(k, []) if x.get("id") != item_id]
            found = found or len(doc[k]) != n
        if found:
            self._save(pid, doc)
        return found

    def set_style(self, pid: str, style_id: str | None) -> dict:
        doc = self.get(pid); doc["style"] = style_id
        return self._save(pid, doc)

    def clear(self, pid: str) -> bool:
        p = self._path(pid)
        if p.is_file():
            p.unlink(); return True
        return False

    @staticmethod
    def conflicts(doc: dict, kind: str, item: dict) -> list[str]:
        """تناقض بسيط وواضح: نفس الموضوع بقيمة مختلفة (مكان بنفس الاسم بموقع ثاني، علاقة نفس الطرفين بنوع ثاني، حقيقة بنفس المفتاح)."""
        out = []
        for old in doc.get(kind, []):
            if kind == "places" and old.get("name") == item.get("name"):
                for f in ("x", "y", "near", "desc"):
                    if f in old and f in item and str(old[f]) != str(item[f]):
                        out.append(f"المكان «{item['name']}»: {f} كان «{old[f]}» وصار «{item[f]}»")
            elif kind == "relations" and {old.get("a"), old.get("b")} == {item.get("a"), item.get("b")} and old.get("rel") != item.get("rel"):
                out.append(f"العلاقة بين «{item.get('a')}» و«{item.get('b')}»: كانت «{old.get('rel')}» وصارت «{item.get('rel')}»")
            elif kind == "facts" and old.get("key") and old.get("key") == item.get("key") and str(old.get("value")) != str(item.get("value")):
                out.append(f"«{item['key']}»: كانت «{old.get('value')}» وصارت «{item.get('value')}»")
        return out

    def brief(self, pid: str, limit: int = 1800) -> str:
        """ملخص قصير يقراه الوكلاء (قراءة بس)."""
        d = self.get(pid)
        if not any(d.get(k) for k in KINDS) and not d.get("style"):
            return ""
        parts = []
        if d.get("style"):
            parts.append(f"أسلوب المشروع: {d['style']}")
        if d.get("places"):
            parts.append("الأماكن: " + "؛ ".join(f"{p.get('name')} ({p.get('desc', '')}{', جنب ' + str(p['near']) if p.get('near') else ''})" for p in d["places"][-15:]))
        if d.get("relations"):
            parts.append("العلاقات: " + "؛ ".join(f"{r.get('a')} {r.get('rel')} {r.get('b')}" for r in d["relations"][-20:]))
        if d.get("facts"):
            parts.append("حقائق: " + "؛ ".join(f"{f.get('key', '')}: {f.get('value', f.get('text', ''))}" for f in d["facts"][-20:]))
        if d.get("prefs"):
            parts.append("تفضيلات الفنان (مؤكدة): " + "؛ ".join(str(p.get("text", p.get("value", ""))) for p in d["prefs"][-15:]))
        return ("ذاكرة المشروع:\n" + "\n".join(parts))[:limit]
