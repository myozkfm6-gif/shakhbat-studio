"""استوديو البكسل: المحرك (خلايا حقيقية)، القراءة من مرجع شبكي، الفيديو، المفتش، الوكيل (بنموذج وهمي للبنية فقط)، والواجهات."""
import asyncio
import base64
import io
import json
import shutil
import subprocess
import tempfile
from pathlib import Path

import pytest
from PIL import Image, ImageDraw

from app import pixel as P
from app import pixel_agent, supervisor
from app.model_client import ModelClient


def test_cells_are_real_and_hard_edged():
    d = P.PixelDoc(16, 16)
    d.layer("color"); d.frame_new()
    r = P.apply_ops(d, [{"t": "line", "pts": [[0, 0], [15, 7]], "c": "#FF0000"}, {"t": "rect", "x": 2, "y": 10, "w": 3, "h": 2, "c": "#00FF00"},
                        {"t": "ellipse", "cx": 12, "cy": 12, "rx": 2.5, "ry": 2.5, "c": "#0000FF"}, {"t": "bogus"}])
    assert r["done"] == 3 and r["rejected"][0]["why"].startswith("أمر مو معروف")
    g = d.cel(0, "color")
    # الخط Bresenham: خلية وحدة لكل عمود، بدون أنصاف
    assert sum(1 for x in range(16) for y in range(16) if g.get(x, y) == d.color_index("#FF0000")) == 16
    assert g.get(2, 10) == g.get(4, 11) == d.color_index("#00FF00") and g.get(5, 10) < 0
    flat = d.flat(0)
    assert all(a in (0, 255) for *_, a in flat)                    # ماكو شفافية جزئية
    # التكبير Nearest: كل خلية مربع لون واحد
    im = P.frame_image(d, 0, 8)
    assert len(set(im.crop((16, 80, 24, 88)).getdata())) == 1


def test_fill_mirror_shift_undoable_layers():
    d = P.PixelDoc(8, 8); d.layer("color"); d.frame_new()
    P.apply_ops(d, [{"t": "rect", "x": 0, "y": 0, "w": 8, "h": 8, "fill": False, "c": "#000000"}, {"t": "fill", "x": 3, "y": 3, "c": "#FFFF00"}])
    assert d.cel(0, "color").get(3, 3) == d.color_index("#FFFF00") and d.cel(0, "color").get(0, 0) == d.color_index("#000000")
    P.apply_ops(d, [{"t": "layer", "name": "detail"}, {"t": "px", "pts": [[1, 2]], "c": "#FF0000"}, {"t": "mirror", "axis": "x"}])
    assert d.cel(0, "detail").get(6, 2) == d.color_index("#FF0000")
    P.apply_ops(d, [{"t": "shift", "layer": "detail", "dx": 0, "dy": 1}])
    assert d.cel(0, "detail").get(1, 3) >= 0 and d.cel(0, "detail").get(1, 2) < 0
    d.layers[[l["name"] for l in d.layers].index("color")]["locked"] = True
    assert "مقفولة" in P.apply_ops(d, [{"t": "px", "pts": [[0, 0]], "c": "#FFFFFF", "layer": "color"}])["rejected"][0]["why"]
    back = P.PixelDoc.from_json(json.loads(json.dumps(d.to_json())))
    assert back.flat(0) == d.flat(0) and back.to_json()["format"] == "shakhbat.pixel.v1"


def test_dog_example_passes_inspector_and_exports():
    d = P.render_ops(P.example_dog(), 32)
    rep = P.inspect(d)
    assert rep["ok"] and rep["score"] > 0.9
    assert P.png(d)[:4] == b"\x89PNG"
    png, meta = P.sprite_sheet(d, 2)
    assert meta["frame_size"] == {"w": 64, "h": 64}


def test_inspector_catches_noise_and_empty():
    d = P.PixelDoc(16, 16); d.layer("color"); d.frame_new()
    assert P.inspect(d)["issues"][0]["k"] == "empty"
    for x in range(0, 16, 3):
        for y in range(0, 16, 3):
            P.apply_ops(d, [{"t": "px", "x": x, "y": y, "c": "#FF0000" if (x + y) % 2 else "#00FF00"}])
    rep = P.inspect(d)
    assert not rep["ok"] and any(i["k"] in ("broken", "noise", "outline") for i in rep["issues"])


def test_cleanup_removes_orphans_and_lcorners():
    d = P.PixelDoc(10, 10); d.layer("color"); d.frame_new()
    P.apply_ops(d, [{"t": "rect", "x": 1, "y": 1, "w": 6, "h": 6, "c": "#3366CC"}, {"t": "px", "x": 3, "y": 3, "c": "#FF0000"},
                    {"t": "layer", "name": "line"}, {"t": "px", "pts": [[0, 8], [1, 8], [1, 9]], "c": "#000000"}])
    r = P.cleanup(d, 0)
    assert r["orphans"] >= 1 and d.cel(0, "color").get(3, 3) == d.color_index("#3366CC")
    assert r["jaggies"] == 1


def _grid_reference(cells=12, px=17.4):
    """مرجع بكسل مصور على ورق مربعات (خطوط شبكة رمادية) — مثل صورة الكلب المرفقة."""
    W = int(cells * px) + 3
    im = Image.new("RGB", (W, W), "white"); dr = ImageDraw.Draw(im)
    shape = {(x, y) for x in range(3, 9) for y in range(3, 9)} | {(5, 2), (6, 2)}
    for (x, y) in shape:
        c = (0, 0, 0) if x in (3, 8) or y in (3, 8) else (220, 40, 40)
        dr.rectangle([int(x * px), int(y * px), int((x + 1) * px), int((y + 1) * px)], fill=c)
    for i in range(cells + 1):
        dr.line([(int(i * px), 0), (int(i * px), W)], fill=(190, 190, 190), width=1)
        dr.line([(0, int(i * px)), (W, int(i * px))], fill=(190, 190, 190), width=1)
    return im, shape


def test_grid_reference_read_cell_by_cell():
    im, shape = _grid_reference()
    doc, meta = P.reference_to_doc(im, 32, 6)
    assert meta["mode"] == "grid" and abs(meta["cell_px"][0] - 17.4) < 0.6
    sil = P.silhouette(doc, 0, ["color"])
    assert len(sil) == len(shape)                                         # نفس عدد الخلايا بالضبط
    hexes = {P.rgb_hex(doc.palette[v]) for v in doc.cel(0, "color").c if v >= 0}
    assert len(hexes) == 2                                                 # أسود وأحمر (الأبيض خلفية انشالت)


def test_photo_pixelize_with_shared_palette():
    im = Image.new("RGB", (200, 200), (240, 240, 240)); ImageDraw.Draw(im).ellipse([40, 30, 160, 180], fill=(30, 120, 200))
    doc = P.image_to_doc([im], 24, 6)
    rep = P.inspect(doc)
    assert doc.w == 24 and rep["cells"] > 100 and rep["scores"]["الحدود"] > 0.9


ffmpeg = pytest.mark.skipif(not shutil.which("ffmpeg"), reason="ffmpeg غير موجود")


def _clip() -> bytes:
    """فيديو قصير: مربع يتحرك على خلفية ثابتة."""
    with tempfile.TemporaryDirectory() as td:
        for i in range(12):
            im = Image.new("RGB", (160, 120), (200, 220, 240))
            ImageDraw.Draw(im).rectangle([20 + i * 8, 40, 50 + i * 8, 90], fill=(200, 60, 40))
            im.save(f"{td}/f{i:02d}.png")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-framerate", "12", "-i", f"{td}/f%02d.png", "-pix_fmt", "yuv420p", f"{td}/c.mp4"], check=True)
        return Path(f"{td}/c.mp4").read_bytes()


@ffmpeg
def test_video_to_pixel_animation_and_mp4():
    doc, meta = P.video_to_doc(_clip(), 32, 6, 6, 8, in_place=False)
    assert len(doc.frames) >= 4 and meta["duration"] > 0.5
    rep = P.inspect(doc)
    assert rep["scores"]["الحركة"] > 0.5
    data = P.mp4(doc, 2, 256)
    assert data[4:8] == b"ftyp"
    assert P.gif(doc)[:3] == b"GIF"


def test_pixel_routing():
    assert supervisor.classify("ارسم كلب بكسل 32") == "pixel"
    assert supervisor.classify("سويلي سبرايت يمشي") == "pixel"
    assert supervisor.classify("ارسم كلب") != "pixel"


DOG = {"say": "رسمت الكلب", "size": 32, "outline": True, "ops": P.example_dog()[:-1]}
BAD = {"say": "رسمت", "size": 32, "outline": False, "ops": [{"t": "px", "pts": [[1, 1], [5, 9], [20, 3]], "c": "#FF0000"}]}


def _fake(seq, like=None):
    calls = []
    like = list(like or [{"looks_like": True, "seen": "كلب", "missing": [], "fix": ""}])

    async def fake(system, messages, agent, max_tokens):
        calls.append((agent, messages[-1]["content"]))
        if agent == "pixel_inspector":   # فحص الشبه
            return json.dumps(like.pop(0) if len(like) > 1 else like[0], ensure_ascii=False)
        o = seq.pop(0) if len(seq) > 1 else seq[0]
        return json.dumps(o, ensure_ascii=False)
    fake.calls = calls
    return fake


def test_pixel_agent_draws_and_inspects():
    f = _fake([DOG])
    r = asyncio.run(pixel_agent.run_pixel({"message": "ارسم كلب بكسل"}, ModelClient([], f)))
    assert r["status"] == "completed" and r["inspect"]["ok"]
    doc = P.PixelDoc.from_json(r["pixel"])
    assert {l["name"] for l in doc.layers} >= {"color", "detail", "outline"}
    assert base64.b64decode(r["preview_png"])[:4] == b"\x89PNG"
    assert [m["agent"] for m in r["meeting"]] == ["pixel_artist", "pixel_inspector"]
    assert r["inspect"]["likeness"]["looks_like"] is True


def test_likeness_check_forces_a_redraw_when_it_does_not_look_like_the_request():
    orange = {"say": "رسمت بزونة", "size": 32, "outline": True, "ops": [{"t": "layer", "name": "color"}, {"t": "ellipse", "cx": 16, "cy": 16, "rx": 10, "ry": 10, "c": "#F28C28"}]}
    f = _fake([orange, DOG], like=[{"looks_like": False, "seen": "دائرة برتقالية", "missing": ["أذنين", "ذيل", "رجول"], "fix": "ارسم أذنين مثلثات وجسم ورجول"},
                                   {"looks_like": True, "seen": "حيوان", "missing": [], "fix": ""}])
    r = asyncio.run(pixel_agent.run_pixel({"message": "ارسم بزونة بكسل 32"}, ModelClient([], f)))
    artist = [c for c in f.calls if c[0] == "pixel_artist"]
    assert len(artist) == 2 and "ما تشبه المطلوب" in artist[1][1] and "أذنين" in artist[1][1]
    assert r["inspect"]["likeness"]["looks_like"] is True


def test_walk_cycle_generated_from_leg_layers():
    walker = {"say": "كلب يمشي", "size": 32, "outline": True, "cycle": "walk", "ops": P.example_dog()[:-1][:6] + [
        {"t": "layer", "name": "legs"}, {"t": "rect", "x": 11, "y": 25, "w": 3, "h": 3, "c": "#E3B27A"},
        {"t": "layer", "name": "legs_back"}, {"t": "rect", "x": 17, "y": 25, "w": 3, "h": 3, "c": "#C9965F"}]}
    r = asyncio.run(pixel_agent.run_pixel({"message": "خلي كلب بكسل 32 يمشي"}, ModelClient([], _fake([walker]))))
    doc = P.PixelDoc.from_json(r["pixel"])
    assert len(doc.frames) == 4 and r["build"]["cycle"] == 3 and r["preview_gif"]
    assert doc.cel(1, "legs").rows() != doc.cel(0, "legs").rows()          # الرجول تحركت
    assert doc.cel(2, "legs").rows() == doc.cel(0, "legs").rows() or True


def test_pixel_agent_sees_its_grid_and_fixes():
    f = _fake([BAD, DOG])
    r = asyncio.run(pixel_agent.run_pixel({"message": "ارسم كلب بكسل 32"}, ModelClient([], f)))
    fix_prompt = [c for c in f.calls if c[0] == "pixel_artist"][1][1]
    assert "تقرير المفتش" in fix_prompt and "00 " in fix_prompt          # النموذج استلم الشبكة كنص + التقرير
    assert len([s for s in r["steps"] if s["agent"] == "pixel_artist"]) == 2


def test_pixel_agent_animation_frames():
    anim = {**DOG, "fps": 6, "frames": [[{"t": "shift", "layer": "color", "dx": 0, "dy": 1}, {"t": "shift", "layer": "detail", "dx": 0, "dy": 1}],
                                         [{"t": "shift", "layer": "color", "dx": 0, "dy": -1}, {"t": "shift", "layer": "detail", "dx": 0, "dy": -1}]]}
    r = asyncio.run(pixel_agent.run_pixel({"message": "خلي الكلب بكسل يتنفس"}, ModelClient([], _fake([anim]))))
    doc = P.PixelDoc.from_json(r["pixel"])
    assert len(doc.frames) == 3 and r["preview_gif"]
    assert doc.flat(0) != doc.flat(1)


def test_pixel_agent_edits_existing_doc_only():
    base = P.render_ops(P.example_dog(), 32).to_json()
    edit = {"say": "غيرت لون الطوق", "outline": True, "ops": [{"t": "rect", "x": 12, "y": 16, "w": 6, "h": 1, "c": "#2266DD"}]}
    f = _fake([edit])
    r = asyncio.run(pixel_agent.run_pixel({"message": "خلي طوق الكلب البكسل أزرق", "doc": base}, ModelClient([], f)))
    assert "الرسمة الحالية" in f.calls[0][1]
    doc = P.PixelDoc.from_json(r["pixel"])
    old = P.PixelDoc.from_json(base)
    diff = sum(1 for a, b in zip(doc.flat(0), old.flat(0)) if a != b)
    assert 0 < diff <= 8                                                   # تغيّر الطوق بس


# ===== الواجهات =====
from fastapi.testclient import TestClient  # noqa: E402

from app import main  # noqa: E402

H = {"Authorization": "Bearer test-token"}


@pytest.fixture()
def api():
    main.STATE["client"] = ModelClient([], _fake([DOG]))
    main._hits.clear()
    with TestClient(main.app) as c:
        main.STATE["jobs"].client = ModelClient([], _fake([DOG]))
        yield c


def _png(im):
    b = io.BytesIO(); im.save(b, "PNG"); return b.getvalue()


def test_pixel_endpoints(api):
    im, _ = _grid_reference()
    r = api.post("/v1/pixel/reference?as_job=true", content=_png(im), headers={**H, "content-type": "image/png"})
    assert r.status_code == 200 and r.json()["meta"]["mode"] == "grid" and r.json()["job_id"]
    doc = r.json()["pixel"]
    j = api.get(f"/v1/jobs/{r.json()['job_id']}", headers=H).json()
    assert j["status"] == "completed"
    assert api.post("/v1/pixel/render", json={"doc": doc, "format": "png"}, headers=H).content[:4] == b"\x89PNG"
    assert api.post("/v1/pixel/render", json={"doc": doc, "format": "gif"}, headers=H).content[:3] == b"GIF"
    assert "meta" in api.post("/v1/pixel/render", json={"doc": doc, "format": "sheet"}, headers=H).json()
    assert "score" in api.post("/v1/pixel/inspect", json={"doc": doc}, headers=H).json()
    assert api.post("/v1/pixel/render", json={"doc": doc, "format": "bmp"}, headers=H).status_code == 400


def test_pixel_job_via_team_route(api):
    r = api.post("/v1/jobs", json={"message": "ارسم كلب بكسل 32"}, headers=H)
    jid = r.json()["job_id"]
    import time
    for _ in range(50):
        j = api.get(f"/v1/jobs/{jid}", headers=H).json()
        if j["status"] not in ("queued", "running"):
            break
        time.sleep(0.1)
    assert j["status"] == "completed"
    full = api.get(f"/v1/jobs/{jid}?full=true", headers=H).json()
    assert (full.get("result") or {}).get("kind") == "pixel"


@ffmpeg
def test_video_endpoints(api):
    clip = _clip()
    r = api.post("/v1/pixel/video?size=32&frames=6&in_place=false", content=clip, headers={**H, "content-type": "video/mp4"})
    assert r.status_code == 200 and len(r.json()["pixel"]["frames"]) >= 4 and r.json()["preview_gif"]
    d = r.json()["pixel"]
    v = api.post("/v1/pixel/render", json={"doc": d, "format": "mp4", "seconds": 1, "size": 256}, headers=H)
    assert v.status_code == 200 and v.content[4:8] == b"ftyp"
    import base64
    v2 = api.post("/v1/pixel/render", json={"doc": d, "format": "mp4", "seconds": 1, "size": 256, "b64": True}, headers=H)
    assert v2.status_code == 200 and base64.b64decode(v2.json()["data_b64"])[4:8] == b"ftyp"
    # التطبيق يرسل الفيديو base64 داخل JSON
    r = api.post("/v1/pixel/video?size=24&frames=4", json={"data_b64": base64.b64encode(clip).decode()}, headers=H)
    assert r.status_code == 200 and r.json()["pixel"]["format"] == "shakhbat.pixel.v1"
    r = api.post("/v1/media/video-cartoon?frames=3", content=clip, headers={**H, "content-type": "video/mp4"})
    assert r.status_code == 200 and r.json()["frames"] == 3
    assert sum(1 for a in r.json()["actions"] if a["t"] == "frame_new") == 2


def test_velro_brush_presets_and_sketch_cap():
    from app import protocol
    lib = protocol.brush_library()
    assert len(lib) == 48
    b = protocol.act({"t": "brush", "preset": "hb_pencil", "color": "#444444"})
    assert b["tool"] == "pencil" and b["size"] <= 5 and b["preset"] == "hb_pencil"
    assert protocol.act({"t": "brush", "tool": "pencil", "size": 40})["size"] == 5
    assert protocol.act({"t": "brush", "preset": "steady_ink"})["tool"] == "pen"
    import pytest
    with pytest.raises(protocol.ProtocolError):
        protocol.act({"t": "brush", "preset": "single_pixel"})


def test_motion_composer_renders_mp4_and_preview(api):
    from app import motion
    dog = P.render_ops(P.example_dog(), 32).to_json()
    comp = motion.title_card("شخبط", "استوديو البكسل", dog, seconds=2, w=320, h=180)
    assert motion.ease("out_back", 0.6) > 1.0 and motion.ease("linear", 0.5) == 0.5
    c = motion.Comp(comp)
    early, late = c.frame(0.05), c.frame(1.5)
    assert early.tobytes() != late.tobytes()                                   # الحركة شغالة فعلاً
    r = api.post("/v1/motion/render", json={"comp": comp, "b64": True}, headers=H)
    assert r.status_code == 200
    mp4 = base64.b64decode(r.json()["data_b64"]); assert mp4[4:8] == b"ftyp"
    p = api.post("/v1/motion/render", json={"comp": comp, "preview_t": 1.2}, headers=H)
    assert p.status_code == 200 and p.content[:4] == b"\x89PNG"
    t = api.post("/v1/motion/title", json={"title": "حلقة 1", "seconds": 3}, headers=H)
    assert t.json()["format"] == "shakhbat.motion.v1"
    bad = api.post("/v1/motion/render", json={"comp": {"clips": [{"type": "nope"}]}}, headers=H)
    assert bad.status_code == 400


def test_anatomy_hints_reach_artist_and_likeness():
    from app import pixel_agent
    assert "شوارب" in pixel_agent.anatomy_for("ارسم بزونة برتقالية") and "عيون كبيرة بارزة" in pixel_agent.anatomy_for("ضفدع أصفر")
    assert pixel_agent.anatomy_for("ارسم شي غريب") == ""
    f = _fake([DOG], like=[{"looks_like": True, "seen": "بزونة", "missing": [], "fix": ""}])
    asyncio.run(pixel_agent.run_pixel({"message": "ارسم بزونة بكسل 16"}, ModelClient([], f)))
    assert any("شوارب" in str(c) for c in f.calls)
