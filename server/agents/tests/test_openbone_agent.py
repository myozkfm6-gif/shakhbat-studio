"""وكيل محرك العظام: يتأكد إن خطوات النموذج تنفذ بخادم OpenBone الحقيقي (MCP) وتطلع ملف .obone + صور + GIF.

النموذج هنا وهمي (يرجّع خطة ثابتة) حتى نفحص الأنبوب؛ الأدوات والمحرك والرسم حقيقية.
يتخطى إذا Node أو حزمة الخادم مو موجودة (OPENBONE_MCP).
"""
import asyncio
import base64
import json

import pytest

from app import openbone_agent as OA
from app.model_client import ModelClient
from app.openbone_mcp import available

needs_mcp = pytest.mark.skipif(not available(), reason="OpenBone MCP غير منصّب (OPENBONE_MCP)")

S = {"stroke": "#1b1b1b", "strokeWidth": 4}
PENGUIN = {"say": "سويت بطريق يلوّح", "plan": ["جسم", "بطن", "راس", "عيون", "منقار", "جناحين", "رجلين"], "done": True, "calls": [
    {"tool": "add_bone", "args": {"name": "body", "length": 120, "rotation": 90}},
    {"tool": "add_bone", "args": {"name": "head", "parent": "body", "length": 60, "x": 120}},
    {"tool": "add_bone", "args": {"name": "wing_l", "parent": "body", "length": 70, "x": 100, "y": 50, "rotation": 160}},
    {"tool": "add_bone", "args": {"name": "wing_r", "parent": "body", "length": 70, "x": 100, "y": -50, "rotation": -160}},
    {"tool": "add_slot", "args": {"name": "wing_l", "bone": "wing_l"}},
    {"tool": "add_shape", "args": {"slot": "wing_l", "shape": "ellipse", "x": 35, "width": 80, "height": 30, "fill": "#2b2b3a", **S}},
    {"tool": "add_slot", "args": {"name": "body", "bone": "body"}},
    {"tool": "add_shape", "args": {"slot": "body", "shape": "ellipse", "x": 60, "width": 150, "height": 120, "fill": "#2b2b3a", **S}},
    {"tool": "add_slot", "args": {"name": "belly", "bone": "body"}},
    {"tool": "add_shape", "args": {"slot": "belly", "shape": "ellipse", "x": 55, "width": 110, "height": 80, "fill": "#f5f5f5"}},
    {"tool": "add_slot", "args": {"name": "head", "bone": "head"}},
    {"tool": "add_shape", "args": {"slot": "head", "shape": "ellipse", "x": 25, "width": 90, "height": 90, "fill": "#2b2b3a", **S}},
    {"tool": "add_slot", "args": {"name": "beak", "bone": "head"}},
    {"tool": "add_shape", "args": {"slot": "beak", "shape": "polygon", "points": [10, -10, 10, 10, -10, 0], "x": 20, "y": -40, "fill": "#f5a623", **S}},
    {"tool": "add_slot", "args": {"name": "wing_r", "bone": "wing_r"}},
    {"tool": "add_shape", "args": {"slot": "wing_r", "shape": "ellipse", "x": 35, "width": 80, "height": 30, "fill": "#2b2b3a", **S}},
    {"tool": "open_project", "args": {"path": "/etc/passwd"}},
    {"tool": "create_animation", "args": {"name": "wave"}},
    {"tool": "set_keys", "args": {"animation": "wave", "target": "bone", "id": "wing_r", "property": "rotation",
                                  "keys": [{"time": 0, "value": -160}, {"time": 0.5, "value": -110}, {"time": 1, "value": -160}]}},
    {"tool": "set_keys", "args": {"animation": "wave", "target": "bone", "id": "head", "property": "rotation",
                                  "keys": [{"time": 0, "value": 0}, {"time": 0.5, "value": 8}, {"time": 1, "value": 0}]}},
]}


def _fake(outputs):
    seq = list(outputs)
    calls = []

    async def fake(system, messages, agent, max_tokens):
        calls.append((agent, messages[-1]["content"], system))
        o = seq.pop(0) if len(seq) > 1 else seq[0]
        return json.dumps(o, ensure_ascii=False)
    fake.calls = calls
    return fake


@needs_mcp
def test_bone_agent_builds_real_rig_and_renders():
    f = _fake([PENGUIN])
    r = asyncio.run(OA.run_openbone({"message": "سويلي بطريق يلوّح بجناحه"}, ModelClient([], f)))
    assert r["status"] == "completed", r
    doc = json.loads(r["obone"])
    names = {b["name"] for b in doc["skeleton"]["bones"]}
    assert {"body", "head", "wing_l", "wing_r"} <= names
    assert len(doc["skeleton"]["slots"]) == 6
    wave = next(a for a in doc["animations"] if a["name"] == "wave")
    assert len(wave["timelines"]) == 2 and r["animation"] == "wave"
    assert base64.b64decode(r["preview_png"])[:4] == b"\x89PNG"
    assert base64.b64decode(r["rig_png"])[:4] == b"\x89PNG"
    assert base64.b64decode(r["preview_gif"])[:3] == b"GIF"
    assert r["inspect"]["ok"] and r["inspect"]["bones"] >= 5
    out = r["steps"][0]["output"]
    assert out["failed"] == 1 and out["ok"] == len(PENGUIN["calls"]) - 1   # open_project انمنع
    system = f.calls[0][2]
    assert "add_shape" in system and "set_keys" in system and "open_project:" not in system


@needs_mcp
def test_bone_agent_feeds_errors_back():
    bad = {"say": "أول محاولة", "done": True, "calls": [{"tool": "add_slot", "args": {"name": "x", "bone": "nope"}}]}
    f = _fake([bad, PENGUIN])
    r = asyncio.run(OA.run_openbone({"message": "بطريق يلوّح"}, ModelClient([], f)))
    assert len(f.calls) == 2
    assert "nope" in f.calls[1][1] or "خطأ" in f.calls[1][1] or "false" in f.calls[1][1]
    assert r["status"] == "completed" and r["inspect"]["ok"]


def test_paths_are_stripped():
    assert OA._clean({"name": "a", "path": "/x", "out": "/y"}) == {"name": "a"}


def test_routing_to_bone_engine():
    from app import supervisor
    assert supervisor.classify("سويلي قطة بالعظام تلوح") == "openbone"
    assert supervisor.classify("بمحرك العظام سوي روبوت يمشي") == "openbone"
    assert supervisor.classify("ارسم كلب بكسل") == "pixel"
    assert supervisor.classify("أي شي", "openbone") == "openbone"
