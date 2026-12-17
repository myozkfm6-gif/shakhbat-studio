"""محرك رسم البوت: نفس أوامر البروتوكول تطلع صورة بطبقات وإطارات."""
from app import protocol, render

ZOZO = {"say": "", "next": "wait", "actions": [
    {"t": "part", "name": "body"}, {"t": "fill_ellipse", "cx": 500, "cy": 620, "rx": 140, "ry": 180, "color": "#F2C94C"},
    {"t": "brush", "tool": "pen", "color": "#111111", "size": 7},
    {"t": "ellipse", "cx": 500, "cy": 620, "rx": 140, "ry": 180},
    {"t": "part", "name": "head"}, {"t": "fill_ellipse", "cx": 500, "cy": 330, "rx": 120, "ry": 120, "color": "#FFE0BD"},
    {"t": "ellipse", "cx": 500, "cy": 330, "rx": 120, "ry": 120},
    {"t": "part", "name": "arm_r"}, {"t": "line", "pts": [[630, 560], [720, 640], [760, 720]]},
    {"t": "part", "name": "arm_l"}, {"t": "line", "pts": [[370, 560], [280, 640], [240, 720]]},
    {"t": "frame_new"}, {"t": "part", "name": "arm_r"}, {"t": "line", "pts": [[630, 560], [720, 480], [760, 400]]},
]}


def test_render_layers_and_frames(tmp_path):
    c = protocol.check(ZOZO)
    res = render.render(c.actions)
    assert res["layers"] == ["body", "head", "arm_r", "arm_l"]
    assert len(res["frames"]) == 2 and len(res["steps"]) >= 4
    img = res["frames"][0]
    # وسط الجسم أصفر، وسط الراس لون جلد، الزاوية ورق أبيض
    k = render.OUT / render.SIZE
    assert img.getpixel((int(500 * k), int(700 * k)))[2] < 120
    assert img.getpixel((int(500 * k), int(330 * k)))[0] > 230
    assert img.getpixel((5, 5)) == (255, 255, 255)
    # الإطار الثاني: الإيد اليمنى ارتفعت (نقطة 760,720 صارت فاضية)
    assert res["frames"][0].getpixel((int(740 * k), int(690 * k))) != res["frames"][1].getpixel((int(740 * k), int(690 * k)))
    out = render.save(res, str(tmp_path / "z"))
    assert set(out) == {"png", "steps", "anim"}
    for p in out.values():
        assert (tmp_path / p.split("/")[-1]).stat().st_size > 1000


def test_eraser_and_revert():
    r = render.Renderer()
    for a in [{"t": "part", "name": "a"}, {"t": "brush", "tool": "pen", "color": "#000000", "size": 20, "opacity": 1},
              {"t": "line", "pts": [[100, 500], [900, 500]], "closed": False, "taper": False}]:
        r.apply(a)
    assert r.frame.layers["a"].getpixel((500, 500))[3] == 255
    r.apply({"t": "brush", "tool": "eraser", "color": "#FF000000", "size": 40, "opacity": 1})
    r.apply({"t": "line", "pts": [[400, 500], [600, 500]], "closed": False, "taper": False})
    assert r.frame.layers["a"].getpixel((500, 500))[3] == 0
    r.apply({"t": "part", "name": "a"})      # إعادة رسم الجزء تحفظ نسخة
    r.apply({"t": "revert", "name": "a"})
    assert r.frame.layers["a"].getpixel((200, 500))[3] == 255
