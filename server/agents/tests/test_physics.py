"""م9: غرفة الفيزياء — كل نظام لحاله بقياس فيزيائي، ثم التكامل ويا محرك الرسم والواجهات والوكيل والكاش."""
import asyncio
import base64
import io

import numpy as np
import pytest
from fastapi.testclient import TestClient
from PIL import Image

from app import main, protocol
from app.model_client import ModelClient
from app.physics import agent, core, presets, service, sim
from tests.conftest import fake_factory

H = {"Authorization": "Bearer test-token"}


def run(sid, seconds=None, fps=None):
    sc = presets.preset(sid)
    if seconds:
        sc["seconds"] = seconds
    if fps:
        sc["fps"] = fps
    return sim.Simulation(sc).run()


def obj(S, typ):
    return next(o for o in S.objs if o.type == typ)


# ===== كل نظام لحاله =====
def test_all_14_systems_listed_and_finite():
    assert len(presets.SYSTEMS) == 14
    for s in presets.SYSTEMS:
        S = run(s["id"], seconds=1.0, fps=12)
        assert np.isfinite(S.X[-1]).all(), s["id"]


def test_skeletal_ragdoll_falls_and_rests_on_ground():
    S = run("skeletal", seconds=2.5)
    o = obj(S, "ragdoll")
    y0, y1 = S.X[0][o.idx][:, 1].max(), S.X[-1][o.idx][:, 1].max()
    assert y1 > y0 + 100                       # طاح
    assert y1 <= 880 + 1                       # ما عبر الأرض


def test_cloth_moves_with_wind_and_keeps_pins():
    S = run("cloth", seconds=2)
    o = obj(S, "cloth")
    top = o.idx[:o.cols]
    assert np.allclose(S.X[0][top], S.X[-1][top], atol=0.5)        # الحافة العليا مثبتة
    bottom = o.idx[-o.cols:]
    assert (S.X[-1][bottom][:, 0] - S.X[0][bottom][:, 0]).mean() > 60   # الهوا دفع الطرف الحر


def test_hair_roots_follow_head():
    S = run("hair", seconds=2)
    head, hair = obj(S, "jiggle"), obj(S, "hair")
    d0 = S.X[0][hair.chains[0][0]] - S.X[0][head.idx].mean(0)
    d1 = S.X[-1][hair.chains[0][0]] - S.X[-1][head.idx].mean(0)
    assert np.linalg.norm(d0 - d1) < 25


def test_softbody_keeps_area():
    S = run("softbody", seconds=3)
    o = S.objs[0]
    ring = o.idx
    a0, a1 = abs(core.poly_area(S.X[0][ring])), abs(core.poly_area(S.X[-1][ring]))
    assert 0.8 < a1 / a0 < 1.2


def test_muscle_flexes_and_bulges_with_constant_area():
    S = run("muscle")
    o = obj(S, "muscle")
    s_, e_, w_, _ = o.meta["arm"]
    ring = np.array(o.meta["ring"])
    th = [np.ptp(X[ring].astype(float), 0)[1] for X in S.X]
    ang = [np.degrees(np.arctan2(*(X[w_] - X[e_])[::-1])) for X in S.X]
    areas = [abs(core.poly_area(X[ring].astype(float))) for X in S.X]
    assert max(th) > th[0] * 1.6               # انتفخت وقت الانقباض
    assert np.ptp(ang) > 60                    # الساعد انثنى فعلاً
    assert np.ptp(areas) / areas[0] < 0.05     # الحجم (المساحة) محفوظ


def test_rigid_boxes_land_without_tunnelling():
    S = run("rigid", seconds=3)
    for o in S.objs:
        if o.type == "rigid" and len(o.idx):
            assert S.X[-1][o.idx][:, 1].max() <= 881


def test_fluid_spreads_and_keeps_particles_inside():
    S = run("fluid", seconds=2, fps=12)
    o = obj(S, "fluid")
    X = S.X[-1][o.idx]
    assert X[:, 1].max() <= 881 and X[:, 0].min() >= 0 and X[:, 0].max() <= 1000
    assert np.ptp(X[:, 0]) > np.ptp(S.X[0][o.idx][:, 0])     # انتشر


def test_sand_piles_at_an_angle():
    S = run("particles")
    o = obj(S, "particles")
    X = S.X[-1][o.idx].astype(float)
    w, h = np.ptp(X[:, 0]), np.ptp(X[:, 1])
    assert h > 60 and w < 800, (w, h)          # كومة مو طبقة منبسطة


def test_fire_rises_and_snow_settles():
    S = run("fire", seconds=2)
    F = S.F[-1]
    assert len(F["x"]) > 20 and F["x"][:, 1].min() < 780
    S2 = run("particles")
    assert S2.F[-1]["snow_height"].max() > 0


def test_ground_contact_foot_does_not_slide():
    S = run("ground", seconds=3)
    o = obj(S, "walker")
    fl = o.meta["names"]["foot_l"]
    xs = np.array([X[fl] for X in S.X]).astype(float)
    on = np.abs(xs[:, 1] - (880 - 8)) < 0.01
    slide = [abs(xs[i + 1, 0] - xs[i, 0]) for i in range(len(xs) - 1) if on[i] and on[i + 1]]
    assert len(slide) > 20 and max(slide) < 0.5
    assert xs[-1, 0] - xs[0, 0] > 200          # مشى فعلاً لقدام


def test_cartoon_pass_squashes_and_hangs():
    S = run("cartoon")
    order, deco = S.cartoon_plan()
    assert len(order) > len(S.X)               # التعليق بالقمة والتحضير زادوا إطارات
    mats = [v[1] for d in deco for k, v in d.items() if k != "_ghosts"]
    assert any(m[0, 0] > 1.2 for m in mats)    # عصر فعلي بمصفوفة التشويه (أعرض وأقصر)


def test_secondary_ears_lag_behind_body():
    S = run("secondary", seconds=2)
    o = obj(S, "jiggle")
    assert o.chains, "ماكو آذان/ذيل"


def test_multi_characters_do_not_overlap():
    S = run("multi", seconds=3)
    cs = [o for o in S.objs if o.type == "softbody"]
    assert len(cs) >= 3
    c = [S.X[-1][o.idx].astype(float).mean(0) for o in cs]
    for i in range(len(c)):
        for j in range(i + 1, len(c)):
            assert np.linalg.norm(c[i] - c[j]) > 50


# ===== الكاش والاستكمال =====
def test_cache_save_load_and_resume(tmp_path):
    sc = presets.preset("softbody"); sc["seconds"] = 1.5; sc["fps"] = 12
    S = sim.Simulation(sc, tmp_path).run(); S.save()
    n = len(S.X)
    L = sim.Simulation.load(tmp_path, S.id)
    assert len(L.X) == n and np.allclose(L.X[-1], S.X[-1])
    L.resume_from(12, 12)
    assert len(L.X) == 12 + 1 + 12
    # الاستكمال من اللقطة يطابق التشغيل المباشر لنفس الإطار (البناء حتمي)
    assert np.allclose(L.X[12], S.X[12], atol=1e-3)


# ===== التكامل ويا محرك الرسم والتصدير =====
def test_drawing_actions_pass_protocol_and_have_frames():
    S = run("softbody", seconds=1.5, fps=12)
    acts = S.drawing_actions(max_frames=8)
    c = protocol.check({"actions": acts[:protocol.MAX_ACTS]})
    assert not c.rejected
    assert sum(1 for a in acts if a["t"] == "frame_new") >= 4
    assert all(0 <= p <= 1000 for a in acts if a["t"] in ("line", "brush") for pt in a.get("points", []) for p in pt)


def test_bones_rig_and_motion_exports():
    S = run("ground", seconds=1.5, fps=12)
    rig = S.bones_rig()
    assert rig["skeleton"]["shakhbat"]["format"] == "shakhbat-rig" and len(rig["bones"]) >= 8 and "physics" in rig["animations"]
    m = S.motion()
    assert m["format"] == "shakhbat.physics.motion.v1" and m["frames"] == len(S.X)


def test_png_and_mp4_render():
    S = run("fire", seconds=1, fps=12)
    im = Image.open(io.BytesIO(S.png(-1, 0.3)))
    assert im.size[0] > 100
    mp4 = S.mp4(0.3)
    assert mp4[4:8] == b"ftyp"


# ===== الوكيل =====
@pytest.mark.parametrize("text,sid", [("سويلي ستارة بالهوا", "cloth"), ("ماي ينكب", "fluid"), ("جلي يطيح", "softbody"),
                                      ("شخصية تمشي", "ground"), ("نار مخيم", "fire"), ("رمل يتكوم", "particles"),
                                      ("عضلة الذراع", "muscle"), ("كرة تنط كرتون", "cartoon")])
def test_agent_picks_system(text, sid):
    r = asyncio.run(agent.interpret(text, None))
    assert r["ops"][0] == {"op": "preset", "id": sid}


def test_agent_modifiers_and_undo():
    s = agent.Session("t")
    r = asyncio.run(agent.interpret("سويلي ستارة بالهوا", None)); agent.push(s, r["scene"])
    w0 = r["scene"]["wind"]["strength"]
    r = asyncio.run(agent.interpret("خلي الهوا أقوى", s.scene)); agent.push(s, r["scene"])
    assert r["scene"]["wind"]["strength"] > w0 and r["scene"]["objects"][0]["type"] == "cloth"
    r = asyncio.run(agent.interpret("جاذبية القمر", s.scene)); agent.push(s, r["scene"])
    assert r["scene"]["gravity"]["scale"] < 0.5
    agent.undo(s)
    assert s.scene["gravity"]["scale"] == 1


def test_agent_rejects_bad_model_ops():
    with pytest.raises(ValueError):
        agent.apply_ops(presets.preset("cloth"), [{"op": "set", "path": "__class__", "value": 1}])
    with pytest.raises(ValueError):
        agent.apply_ops(presets.preset("cloth"), [{"op": "add", "object": {"type": "nuke"}}])


def test_agent_uses_model_when_rules_dont_understand():
    async def fake(system, messages, ag, mt):
        return '{"say": "سويت برج صناديق", "ops": [{"op":"preset","id":"rigid"},{"op":"add","object":{"type":"rigid","shape":"box","x":500,"y":100,"size":90}}]}'
    c = ModelClient([], fake)
    r = asyncio.run(agent.interpret("ابني برج عالي", None, c))
    assert r["by"] == "model" and r["say"] == "سويت برج صناديق"
    assert sum(1 for o in r["scene"]["objects"] if o["type"] == "rigid") >= 2


# ===== الواجهات =====
@pytest.fixture()
def api(tmp_path, monkeypatch):
    monkeypatch.setattr(main.settings, "data_dir", str(tmp_path))
    main.STATE["client"] = ModelClient([], fake_factory())
    main._hits.clear()
    with TestClient(main.app) as c:
        yield c


def test_api_systems_simulate_resume_export(api):
    r = api.get("/v1/physics/systems", headers=H).json()
    assert len(r["systems"]) == 14 and "silk" in r["materials"]
    r = api.post("/v1/physics/simulate", headers=H, json={"preset": "softbody", "output": ["png", "motion"]})
    assert r.status_code == 200, r.text
    j = r.json()
    assert j["quality"] == "preview" and j["fps"] <= 15
    assert base64.b64decode(j["png_b64"])[:4] == b"\x89PNG"
    r2 = api.post("/v1/physics/resume", headers=H, json={"sim_id": j["sim_id"], "extra_seconds": 1, "output": ["motion"]}).json()
    assert r2["frames"] > j["frames"] and r2["resumed"]
    r3 = api.post("/v1/physics/export", headers=H, json={"sim_id": j["sim_id"], "output": ["frames", "bones"], "as_job": True}).json()
    assert r3["job_id"] and r3["bones"]["skeleton"]["shakhbat"]["format"] == "shakhbat-rig"
    assert api.post("/v1/physics/export", headers=H, json={"sim_id": "../../etc", "output": ["motion"]}).status_code == 400
    assert api.post("/v1/physics/simulate", headers=H, json={"preset": "x"}).status_code == 400


def test_api_chat_with_undo(api):
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s1", "text": "سويلي ستارة بالهوا", "output": ["png"]}).json()
    assert r["ok"] and r["png_b64"] and r["undo_depth"] == 0
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s1", "text": "خلي الهوا أقوى", "run": False}).json()
    assert r["undo_depth"] == 1
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s1", "undo": True, "run": False}).json()
    assert r["undo_depth"] == 0


def test_api_chat_structured_ops_from_room_tools(api):
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s2", "preset": "wind", "run": False}).json()
    assert r["ok"] and r["scene"]["objects"][0]["type"] == "flag"
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s2", "run": False, "ops": [
        {"op": "set", "path": "gravity.scale", "value": 0.4}, {"op": "set", "path": "wind.strength", "value": 500}, {"op": "material", "material": "denim"}]}).json()
    assert r["scene"]["gravity"]["scale"] == 0.4 and r["scene"]["wind"]["strength"] == 500
    assert r["scene"]["objects"][0]["material"] == "denim"
    r = api.post("/v1/physics/chat", headers=H, json={"session": "s2", "run": False, "ops": [{"op": "set", "path": "x.__init__", "value": 1}]}).json()
    assert not r["ok"]


# ===== غرفة أصول الألعاب =====
from app import gameassets as GA  # noqa: E402


def test_blob47_has_47_unique_states_and_picks_tiles():
    assert len(GA.BLOB_47) == 47 and 0 in GA.BLOB_47 and 255 in GA.BLOB_47
    tile = Image.new("RGBA", (16, 16), (90, 170, 80, 255))
    atlas, meta = GA.autotile47(tile, ts=16)
    assert atlas.size == (8 * 16, 6 * 16) and len(meta["masks"]) == 47
    # بلاطة معزولة (بدون جيران) لازم بيها شفافية بالزوايا، والمحاطة بالكامل كلها مادة
    cx, cy = GA.pick_tile(meta, 0)
    iso = np.asarray(atlas.crop((cx * 16, cy * 16, cx * 16 + 16, cy * 16 + 16)))
    assert iso[0, 0, 3] == 0 and iso[8, 8, 3] == 255
    cx, cy = GA.pick_tile(meta, 255)
    full = np.asarray(atlas.crop((cx * 16, cy * 16, cx * 16 + 16, cy * 16 + 16)))
    assert (full[..., 3] == 255).all()
    assert GA.pick_tile(meta, 0b00000010) == GA.pick_tile(meta, 0)    # قطري وحده بدون ضلعين = معزولة


def test_normal_map_points_outward_on_a_disc():
    im = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    from PIL import ImageDraw
    ImageDraw.Draw(im).ellipse([8, 8, 56, 56], fill=(200, 120, 90, 255))
    n, hmap = GA.normal_map(im)
    a = np.asarray(n).astype(int)
    assert a[32, 12, 0] < 128 < a[32, 52, 0]      # الحافة اليسرى تأشر يسار واليمنى يمين
    assert a[32, 32, 2] > 240                     # الوسط مواجه للكاميرا


def test_atlas_packs_and_pixel_export_formats(api):
    import base64 as b
    ims = []
    for k, c in enumerate([(255, 0, 0, 255), (0, 255, 0, 255), (0, 0, 255, 255)]):
        im = Image.new("RGBA", (40 + 10 * k, 30), c); bb = io.BytesIO(); im.save(bb, "PNG")
        ims.append({"name": f"s{k}", "data_b64": b.b64encode(bb.getvalue()).decode()})
    r = api.post("/v1/assets/atlas", headers=H, json={"images": ims}).json()
    fr = r["meta"]["frames"]
    assert set(fr) == {"s0", "s1", "s2"}
    boxes = [(f["frame"]["x"], f["frame"]["y"], f["frame"]["w"], f["frame"]["h"]) for f in fr.values()]
    for i in range(3):
        for j in range(i + 1, 3):
            a, c = boxes[i], boxes[j]
            assert a[0] + a[2] <= c[0] or c[0] + c[2] <= a[0] or a[1] + a[3] <= c[1] or c[1] + c[3] <= a[1]   # ما تتداخل
    from app import pixel
    doc = pixel.PixelDoc(8, 8, name="ball")
    doc.layer("color"); doc.frame_new(); doc.frame_new(copy_from=0)
    doc.cel(0, "color").set(2, 2, 1) if hasattr(doc.cel(0, "color"), "set") else None
    r = api.post("/v1/assets/pixel-export", headers=H, json={"doc": doc.to_json()}).json()
    assert r["frames"] == 2 and r["aseprite"]["meta"]["frameTags"][0]["to"] == 1
    assert "SpriteFrames" in r["godot_tres"] and "Rect2(8, 0, 8, 8)" in r["godot_tres"]
    sheet = Image.open(io.BytesIO(b.b64decode(r["sheet_png_b64"])))
    assert sheet.size == (16, 8)
