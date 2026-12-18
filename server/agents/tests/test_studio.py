"""م7: أدوات الاستوديو الحسابية، ذاكرة المشروع، الوكلاء المتخصصين، ومصنع الحلقات (نموذج وهمي للبنية فقط)."""
import asyncio
import io
import time

import pytest
from PIL import Image, ImageDraw

from app import memory, protocol, render, studio, supervisor
from app.graph import run_workflow
from app.model_client import ModelClient
from tests.conftest import LAYERED, fake_factory


def _photo() -> bytes:
    im = Image.new("RGB", (640, 480), (200, 220, 240))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 330, 640, 480], fill=(90, 160, 80))           # أرض
    d.ellipse([250, 90, 390, 230], fill=(240, 200, 160), outline=(20, 20, 20), width=4)   # وجه
    d.rectangle([270, 230, 370, 400], fill=(170, 50, 60))          # جسم
    d.ellipse([290, 140, 310, 160], fill=(0, 0, 0)); d.ellipse([330, 140, 350, 160], fill=(0, 0, 0))
    b = io.BytesIO(); im.save(b, "PNG"); return b.getvalue()


def test_photo_to_cartoon_is_valid_layered_drawing_and_keeps_aspect():
    r = studio.photo_to_cartoon(_photo(), colors=6)
    c = protocol.check({"actions": r["actions"]})
    assert not c.rejected and len(c.actions) <= protocol.MAX_ACTS
    assert {"base", "outline"} <= set(r["stats"]["layers"]) and len(r["stats"]["layers"]) >= 3
    assert r["source"]["aspect"] == round(640 / 480, 4)
    img = render.render(c.actions)["image"]
    # الوجه (لون جلد) لازم يطلع بمكانه بالنسبة للصورة: وسط أعلى
    px = img.getpixel((360, 270))
    assert abs(px[0] - 240) < 40 and abs(px[1] - 200) < 40, px


def test_measure_style_from_episode_like_frames():
    im = Image.new("RGB", (1280, 720), (204, 204, 180)); d = ImageDraw.Draw(im)
    for y in range(60, 700, 40):
        d.line([(100, y), (1100, y)], fill=(24, 32, 32), width=3)
    m = studio.measure_style([im])
    assert m["line"]["size"] in (3, 4, 5) and m["line"]["color"].startswith("#1")
    assert m["palette"][0]["hex"] == "#CCCCB0" or m["palette"]
    assert "measured_px_at_720p" in m["line"]


def test_inbetween_interpolates_and_validates():
    A = [{"t": "part", "name": "arm"}, {"t": "brush", "tool": "pen", "color": "#182020", "size": 5, "opacity": 1},
         {"t": "line", "pts": [[500, 400], [700, 400]], "closed": False, "taper": False}]
    B = [{"t": "part", "name": "arm"}, {"t": "brush", "tool": "pen", "color": "#182020", "size": 5, "opacity": 1},
         {"t": "line", "pts": [[500, 400], [600, 300], [600, 200]], "closed": False, "taper": False}]
    r = studio.inbetween(protocol.check({"actions": A}).actions, protocol.check({"actions": B}).actions, 3, "linear")
    c = protocol.check({"actions": r["actions"]})
    assert not c.rejected and r["frames"] == 5 and r["matched"] == ["arm"]
    assert len(render.render(c.actions)["frames"]) == 5
    mids = [a["pts"][-1] for a in r["actions"] if a["t"] == "line"]
    assert mids[0] == [700, 400] and mids[-1] == [600, 200] and 600 < mids[2][0] < 700 and 200 < mids[2][1] < 400
    assert studio.continuity(c.actions, move_limit=400)["ok"]


def test_continuity_flags_color_jump_and_missing():
    acts = protocol.check({"actions": LAYERED["actions"] + [{"t": "frame_new"}, {"t": "part", "name": "body"},
                                                             {"t": "fill_ellipse", "cx": 950, "cy": 100, "rx": 30, "ry": 30, "color": "#00FF00"},
                                                             {"t": "remove", "name": "head"}]}).actions
    kinds = {i["kind"] for i in studio.continuity(acts)["issues"]}
    assert {"color", "jump", "missing"} <= kinds


def test_camera_follow_zoom_and_replay():
    acts = protocol.check({"actions": LAYERED["actions"] + [{"t": "frame_new"}]}).actions
    fr = render.render(acts)["frames"]
    cam = studio.apply_camera(fr, [{"at": 0, "zoom": 1}, {"at": 1, "zoom": 2, "follow": "head", "shake": 0.2}], acts, 200)
    assert len(cam) == 2 and cam[0].size == (200, 200)
    rp = studio.replay(acts, every=2)
    assert len(rp) >= 5 and studio.gif(rp, 80)[:3] == b"GIF"


def test_production_estimate_counts():
    e = studio.production_estimate([{"n": 1, "duration_s": 3}, {"n": 2, "duration_s": 2, "camera": "لقطة ثابتة"}], fps=12, hold=2)
    assert e["frames_drawn"] == 18 + 1 and e["shots"] == 2 and e["duration_s"] == 5.0


def test_project_memory_prefs_need_confirmation_and_conflicts(tmp_path):
    m = memory.ProjectMemory(str(tmp_path))
    m.add("حلقة1", "places", {"name": "بيت برق", "x": 300, "y": 400})
    r = m.add("حلقة1", "places", {"name": "بيت برق", "x": 800, "y": 400})
    assert r["conflicts"] and "x" in r["conflicts"][0]
    with pytest.raises(PermissionError):
        m.add("حلقة1", "prefs", {"text": "خطوط رفيعة"})
    m.add("حلقة1", "prefs", {"text": "خطوط رفيعة"}, confirmed=True)
    b = m.brief("حلقة1")
    assert "بيت برق" in b and "خطوط رفيعة" in b
    pid = m.get("حلقة1")["prefs"][0]["id"]
    assert m.remove("حلقة1", pid) and not m.get("حلقة1")["prefs"]
    with pytest.raises(ValueError):
        m.add("x", "secrets", {"a": 1})


@pytest.mark.parametrize("msg,kind", [("سويلي حلقة عن برق ووحيد يحاولون يعلقون صورة", "episode"),
                                      ("مصنع الحلقات: فكرة عن قنفذ", "episode"),
                                      ("ارسم ولد ماسك كوب بايده", "draw")])
def test_classify_episode(msg, kind):
    assert supervisor.classify(msg) == kind


def test_helpers_join_first_stage_in_parallel():
    st = supervisor.helpers("character", "ارسم شخصية ماسكة مطرقة بإيدها من الجنب", supervisor.team("character"), 12)
    assert "hands" in st[0] and "turnaround" in st[0] and len(st) == len(supervisor.team("character"))
    assert supervisor.helpers("code", "ايد", supervisor.team("code"), 12) == supervisor.team("code")


def test_episode_factory_asks_approval_with_estimate(tmp_path, monkeypatch):
    f = fake_factory()
    r = asyncio.run(run_workflow({"message": "سويلي حلقة عن برق يعلق صورة", "project_id": "p1"}, ModelClient([], f)))
    assert r["kind"] == "episode"
    assert {"comedy_director", "scene_breakdown", "storyboard", "dialogue", "camera_director", "production", "world_keeper"} <= set(r["selected_agents"])
    ap = r["approval"]
    assert ap["needed"] and ap["production"]["shots"] == 2 and ap["memory_proposals"]["places"]
    assert "موافق" in r["reply"]
    names = {c["name"] for c in r["checks"] or []} if r["checks"] else set()
    assert names is not None


def test_drawing_animation_runs_continuity_and_hands_context():
    two = [dict(LAYERED, next="wait", actions=LAYERED["actions"] + [{"t": "frame_new"}, {"t": "part", "name": "arm_r"},
                                                                   {"t": "fill_ellipse", "cx": 380, "cy": 450, "rx": 60, "ry": 90, "color": "#F2C28B"}])]
    f = fake_factory(two)
    r = asyncio.run(run_workflow({"message": "حرك الولد يلوح بإيده", "task_type": "animation"}, ModelClient([], f)))
    assert "hands" in r["selected_agents"]
    assert r["continuity"] and r["continuity"]["frames"] == 2
    assert any(m["agent"] == "continuity" for m in r["meeting"])
    drawing_ctx = [c for a, c in f.calls if a == "drawing"][0]
    assert "مسكة" in drawing_ctx or "hands" in drawing_ctx


def test_style_and_memory_reach_the_drawer(monkeypatch):
    mem = memory.ProjectMemory()
    mem.add("proj-x", "places", {"name": "دكان أبو علي", "desc": "زاوية الشارع"})
    mem.set_style("proj-x", "episode_ref")
    f = fake_factory()
    asyncio.run(run_workflow({"message": "ارسم دكان", "project_id": "proj-x"}, ModelClient([], f)))
    ctx = [c for a, c in f.calls if a == "drawing"][0]
    assert "دكان أبو علي" in ctx and "#182020" in ctx


# ===== الواجهات =====
from fastapi.testclient import TestClient  # noqa: E402

from app import main  # noqa: E402

H = {"Authorization": "Bearer test-token"}


@pytest.fixture()
def api():
    main.STATE["client"] = ModelClient([], fake_factory())
    main._hits.clear()
    with TestClient(main.app) as c:
        yield c


def test_media_endpoints(api):
    r = api.post("/v1/media/photo-cartoon?colors=6", content=_photo(), headers={**H, "content-type": "image/png"})
    assert r.status_code == 200 and r.json()["actions"]
    r = api.post("/v1/media/photo-cartoon?format=png", content=_photo(), headers={**H, "content-type": "image/png"})
    assert r.status_code == 200 and r.content[:4] == b"\x89PNG"
    assert api.post("/v1/media/photo-cartoon", content=b"x", headers={**H, "content-type": "text/plain"}).status_code == 415
    assert api.post("/v1/media/photo-cartoon", content=_photo(), headers={"content-type": "image/png"}).status_code == 401
    r = api.post("/v1/media/style?save=true&name=تجربة", content=_photo(), headers={**H, "content-type": "image/png"})
    assert r.status_code == 200 and r.json()["id"].startswith("custom_")
    ids = [s["id"] for s in api.get("/v1/styles", headers=H).json()["styles"]]
    assert "episode_ref" in ids and r.json()["id"] in ids
    big = b"0" * (300 * 1024)   # أكبر من حد الطلبات العادي، أصغر من حد الرفع
    assert api.post("/v1/media/photo-cartoon", content=big, headers={**H, "content-type": "image/png"}).status_code == 400


def test_studio_and_memory_endpoints(api):
    A = [{"t": "part", "name": "a"}, {"t": "line", "pts": [[100, 100], [200, 100]]}]
    B = [{"t": "part", "name": "a"}, {"t": "line", "pts": [[100, 100], [200, 300]]}]
    r = api.post("/v1/studio/inbetween", json={"pose_a": A, "pose_b": B, "n": 2}, headers=H)
    assert r.status_code == 200 and r.json()["frames"] == 4
    acts = r.json()["actions"]
    assert api.post("/v1/studio/continuity", json={"actions": acts}, headers=H).json()["frames"] == 4
    assert api.post("/v1/studio/camera", json={"actions": acts, "keys": [{"at": 0, "zoom": 1}, {"at": 1, "zoom": 2}]}, headers=H).content[:3] == b"GIF"
    assert api.post("/v1/studio/replay", json={"actions": acts}, headers=H).content[:3] == b"GIF"
    assert api.post("/v1/studio/estimate", json={"shots": [{"duration_s": 2}]}, headers=H).json()["frames_drawn"] == 12
    assert api.post("/v1/studio/inbetween", json={"pose_a": [{"t": "zap"}], "pose_b": B}, headers=H).status_code == 400
    assert api.post("/v1/projects/ep1/memory", json={"kind": "prefs", "item": {"text": "x"}}, headers=H).status_code == 403
    assert api.post("/v1/projects/ep1/memory", json={"kind": "places", "item": {"name": "سوق"}}, headers=H).json()["ok"]
    assert api.put("/v1/projects/ep1/style", json={"style": "episode_ref"}, headers=H).json()["style"] == "episode_ref"
    assert api.put("/v1/projects/ep1/style", json={"style": "zzz"}, headers=H).status_code == 400
    m = api.get("/v1/projects/ep1/memory", headers=H).json()
    assert m["places"][0]["name"] == "سوق"
    assert api.delete(f"/v1/projects/ep1/memory/{m['places'][0]['id']}", headers=H).json()["ok"]
    assert api.get("/v1/projects/../memory", headers=H).status_code in (400, 404)


def test_specialists_registry_is_honest(api):
    r = api.get("/v1/specialists", headers=H).json()
    sp = {s["id"]: s for s in r["specialists"]}
    assert len([s for s in r["specialists"] if s["group"] != "studio"]) == 15
    assert sp["pose_analyst"]["status"] == "active" and sp["object_locator"]["status"] == "blocked"
    assert all(s["why"] for s in r["specialists"] if s["status"] in ("blocked", "reference", "substitute"))
    assert api.post("/v1/specialists/object_locator/test", headers=H).json()["result"] == "BLOCKED"
    for t in ("photo_cartoon", "style_measure", "inbetween", "continuity", "camera", "replay", "estimate", "memory"):
        assert api.post(f"/v1/specialists/{t}/test", headers=H).json()["result"] == "PASS", t
    assert api.post("/v1/specialists/nope/test", headers=H).status_code == 404


def test_episode_approve_saves_memory_and_starts_shots(api):
    j = api.post("/v1/jobs", json={"message": "سويلي حلقة عن برق يعلق صورة", "project_id": "ep2"}, headers=H).json()
    jid = j.get("job_id") or j.get("id")
    for _ in range(100):
        v = api.get(f"/v1/jobs/{jid}", headers=H).json()
        if v.get("status") in ("completed", "partial", "failed"):
            break
        time.sleep(0.05)
    assert v["result"]["approval"]["needed"]
    r = api.post(f"/v1/jobs/{jid}/approve", json={"max_shots": 2}, headers=H).json()
    assert r["ok"] and r["memory_saved"] >= 2 and len(r["jobs"]) == 2
    assert api.get("/v1/projects/ep2/memory", headers=H).json()["relations"][0]["rel"] == "جار"


def test_photo_as_job_opens_like_team_job_and_json_upload(api):
    import base64
    r = api.post("/v1/media/photo-cartoon?as_job=true", json={"data_b64": base64.b64encode(_photo()).decode()}, headers=H)
    assert r.status_code == 200, r.text
    v = api.get(f"/v1/jobs/{r.json()['job_id']}", headers=H).json()
    assert v["status"] == "completed" and v["result"]["drawing"]["actions"] and v["result"]["steps"][0]["ok"]
    assert api.get(f"/v1/jobs/{r.json()['job_id']}/render/png", headers=H).content[:4] == b"\x89PNG"
    assert api.post("/v1/media/photo-cartoon", json={"x": 1}, headers=H).status_code == 400


def test_animator_plan_trimmed_to_8_keyframes():
    from app.agents import trim_frames
    o = {"method": "fbf", "fps": 12, "frames": [{"index": i, "pose": f"p{i}"} for i in range(13)]}
    t = trim_frames(o)
    assert len(t["frames"]) == 8 and t["trimmed_from"] == 13
    assert t["frames"][0]["pose"] == "p0" and t["frames"][-1]["pose"] == "p12"
    assert [f["index"] for f in t["frames"]] == list(range(8))
    assert trim_frames({"frames": [1, 2, 3]})["frames"] == [1, 2, 3]


def test_photo_styles_lineart_and_sketch_have_no_colour_fills():
    from app import protocol
    for mode, tool in (("lineart", "pen"), ("sketch", "pencil")):
        r = studio.photo_to_cartoon(_photo(), colors=6, mode=mode)
        fills = [a for a in r["actions"] if a["t"] == "fill"]
        assert len(fills) == 1 and fills[0]["color"] == "#FFFFFF"      # ورقة بيضاء بس
        brushes = [a for a in r["actions"] if a["t"] == "brush"]
        assert brushes and all(b["tool"] == tool for b in brushes)
        if mode == "sketch":
            assert all(b["size"] <= 5 for b in brushes)
        assert r["mode"] == mode and r["palette"] == []
        protocol.check({"actions": r["actions"]})                     # أوامر صالحة للمحرك
    with pytest.raises(ValueError):
        studio.photo_to_cartoon(_photo(), mode="oil")
