"""اختبارات الـAPI بنموذج وهمي (Mock): المصادقة، الحجم، المهام، البث، الإلغاء، الشخصيات."""
import json
import time

import pytest
from fastapi.testclient import TestClient

from app import main
from app.model_client import ModelClient
from tests.conftest import fake_factory

H = {"Authorization": "Bearer test-token"}


@pytest.fixture()
def api():
    main.STATE["client"] = ModelClient([], fake_factory())
    main._hits.clear()
    with TestClient(main.app) as c:
        yield c


def test_health_and_agents(api):
    assert api.get("/health").json()["agents"] == 21
    assert api.get("/v1/agents").status_code == 401
    assert len(api.get("/v1/agents", headers=H).json()["agents"]) == 21


def test_auth_and_limits(api):
    assert api.post("/v1/run", json={"message": "x"}).status_code == 401
    assert api.post("/v1/run", json={"message": "x"}, headers={"Authorization": "Bearer wrong"}).status_code == 401
    assert api.post("/v1/run", content=b"{" + b" " * 300000 + b"}", headers={**H, "content-type": "application/json"}).status_code == 413
    assert api.post("/v1/run", json={"message": ""}, headers=H).status_code == 422
    assert api.post("/v1/run", json={"message": "x", "agents": ["hacker"]}, headers=H).status_code == 422


def test_run_compat_shape(api):
    r = api.post("/v1/run", json={"message": "ارسملي شخصية اسمها بلبل", "source": "test"}, headers=H).json()
    assert r["status"] == "completed" and r["kind"] == "character"
    assert r["selected_agents"][0] == "planner" and r["drawing"]["actions"] and r["result"]


def test_job_events_and_status(api):
    jid = api.post("/v1/jobs", json={"message": "سويلي مشهد حديقة"}, headers=H).json()["job_id"]
    with api.stream("GET", f"/v1/jobs/{jid}/events", headers=H) as s:
        evs = [json.loads(l[5:]) for l in s.iter_lines() if l.startswith("data:")]
    types = [e["type"] for e in evs]
    assert types[0] == "started" and "plan" in types and "agent_start" in types and types[-1] == "result"
    st = api.get(f"/v1/jobs/{jid}", headers=H).json()
    assert st["status"] == "completed" and st["result"]["kind"] == "scene"


def test_cancel_job(api):
    import asyncio
    async def slow(system, messages, agent, max_tokens):
        await asyncio.sleep(20); return "{}"
    main.STATE["client"].fake = slow
    jid = api.post("/v1/jobs", json={"message": "ارسم"}, headers=H).json()["job_id"]
    time.sleep(0.3)
    assert api.delete(f"/v1/jobs/{jid}", headers=H).status_code == 200
    for _ in range(30):
        if api.get(f"/v1/jobs/{jid}", headers=H).json()["status"] == "cancelled":
            break
        time.sleep(0.1)
    assert api.get(f"/v1/jobs/{jid}", headers=H).json()["status"] == "cancelled"


def test_characters_api_and_path_safety(api):
    assert api.put("/v1/characters/لوزة", json={"name": "لوزة", "colors": {"skin": "#FFCC99"}}, headers=H).json()["version"] == 1
    assert api.put("/v1/characters/لوزة", json={"name": "لوزة", "colors": {"skin": "#FFAA88"}, "note": "بشرة أغمق"}, headers=H).json()["version"] == 2
    d = api.get("/v1/characters/لوزة", headers=H).json()
    assert d["colors"]["skin"] == "#FFAA88" and d["history"][0]["data"]["colors"]["skin"] == "#FFCC99" and "بشرة أغمق" in d["approved_changes"]
    assert api.get("/v1/characters/..%2F..%2Fetc%2Fpasswd", headers=H).status_code in (400, 404)


def test_rate_limit(api):
    codes = [api.post("/v1/jobs", json={"message": "ارسم"}, headers=H).status_code for _ in range(35)]
    assert 429 in codes
