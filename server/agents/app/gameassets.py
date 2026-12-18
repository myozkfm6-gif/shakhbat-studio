"""غرفة أصول الألعاب: أدوات حسابية على المعالج (بدون نماذج) لتحويل رسومات شخبط لأصول ألعاب جاهزة.

مأخوذ ومكيّف من GameAssetStudio (MIT, Copyright (c) 2026 JaySpiffy):
- canonical_blob_mask / BLOB_47_MASKS: نفس منطق اختزال قناع الجيران الثمانية لـ47 حالة (world_kit.py).
- شكل حافة البلاط (حواف، زوايا خارجية دائرية، زوايا داخلية) مبسط من _blob_autotile_mask_cached بدون التموج العشوائي.
- الخريطة العمودية (Normal map): نفس فكرة _height_to_normal_map (مشتقات Scharr للارتفاع ← متجه عمودي)، منفذة بـnumpy بدل scipy.
الباقي (مرصوص الأطلس، تصدير Aseprite/Godot من مستند البكسل) مكتوب هنا.
"""
from __future__ import annotations

import io
import json
import math

import numpy as np
from PIL import Image

# ===== 47-tile blob autotile =====
N, NE, E, SE, S, SW, W, NW = 1, 2, 4, 8, 16, 32, 64, 128


def canonical_blob_mask(raw: int) -> int:
    """يختزل قناع الجيران الثمانية لوحدة من 47 حالة صالحة (القطري ينحسب بس إذا الضلعين المجاورين موجودين)."""
    m = int(raw) & 255
    if not ((m & N) and (m & E)):
        m &= ~NE
    if not ((m & S) and (m & E)):
        m &= ~SE
    if not ((m & S) and (m & W)):
        m &= ~SW
    if not ((m & N) and (m & W)):
        m &= ~NW
    return m


BLOB_47 = tuple(sorted({canonical_blob_mask(m) for m in range(256)}))
assert len(BLOB_47) == 47


def _tile_weight(ts: int, mask: int, edge_ratio: float = 0.19) -> tuple[np.ndarray, np.ndarray]:
    """(وزن المادة الأساسية، وزن الحافة) لبلاطة وحدة حسب قناعها."""
    yy, xx = np.mgrid[0:ts, 0:ts].astype(np.float32)
    edge = max(2.0, ts * edge_ratio)
    dist = np.full((ts, ts), float(ts), np.float32)
    if not mask & N:
        dist = np.minimum(dist, yy - edge)
    if not mask & S:
        dist = np.minimum(dist, (ts - 1 - yy) - edge)
    if not mask & W:
        dist = np.minimum(dist, xx - edge)
    if not mask & E:
        dist = np.minimum(dist, (ts - 1 - xx) - edge)
    rad = max(2.0, ts * min(0.14, edge_ratio * 0.75))
    for cond, cx, cy in (((not mask & N) and (not mask & W), edge + rad, edge + rad),
                         ((not mask & N) and (not mask & E), ts - 1 - edge - rad, edge + rad),
                         ((not mask & S) and (not mask & W), edge + rad, ts - 1 - edge - rad),
                         ((not mask & S) and (not mask & E), ts - 1 - edge - rad, ts - 1 - edge - rad)):
        if cond:
            region = ((xx < cx) if cx < ts / 2 else (xx > cx)) & ((yy < cy) if cy < ts / 2 else (yy > cy))
            dist = np.where(region, np.minimum(dist, rad - np.hypot(xx - cx, yy - cy)), dist)
    for cond, cx, cy in (((mask & N) and (mask & W) and not mask & NW, 0.0, 0.0),
                         ((mask & N) and (mask & E) and not mask & NE, ts - 1.0, 0.0),
                         ((mask & S) and (mask & W) and not mask & SW, 0.0, ts - 1.0),
                         ((mask & S) and (mask & E) and not mask & SE, ts - 1.0, ts - 1.0)):
        if cond:
            dist = np.minimum(dist, np.hypot(xx - cx, yy - cy) - edge)
    weight = np.clip(dist + 0.5, 0.0, 1.0)          # حافة حادة (بكسل) بدون تنعيم
    if mask == 255:
        weight[:] = 1.0
    rim = ((dist > -0.5) & (dist < max(1.0, ts * 0.06))).astype(np.float32) * (0.0 if mask == 255 else 1.0)
    return weight, rim


def autotile47(tile: Image.Image, ts: int = 32, rim: tuple[int, int, int] | None = None, columns: int = 8) -> tuple[Image.Image, dict]:
    """من بلاطة وحدة (مادة) ← أطلس 47 بلاطة (حواف وزوايا داخلية/خارجية) + خريطة قناع ← مكان، تنفع لـGodot/Tiled/Unity."""
    src = tile.convert("RGBA").resize((ts, ts), Image.NEAREST)
    a = np.asarray(src).astype(np.float32)
    if rim is None:   # الحافة: نسخة أغمق من متوسط لون المادة
        mean = a[..., :3][a[..., 3] > 0].mean(0) if (a[..., 3] > 0).any() else np.array([120, 120, 120])
        rim = tuple(int(v * 0.45) for v in mean)
    rows = math.ceil(len(BLOB_47) / columns)
    out = np.zeros((rows * ts, columns * ts, 4), np.float32)
    coords = {}
    for k, m in enumerate(BLOB_47):
        wgt, rw = _tile_weight(ts, m)
        t = a.copy()
        t[..., :3] = t[..., :3] * (1 - rw[..., None]) + np.array(rim, np.float32) * rw[..., None]
        t[..., 3] = t[..., 3] * wgt
        cx, cy = k % columns, k // columns
        out[cy * ts:(cy + 1) * ts, cx * ts:(cx + 1) * ts] = t
        coords[m] = [cx, cy]
    meta = {"format": "shakhbat.autotile47.v1", "tile_size": ts, "columns": columns, "rows": rows,
            "bits": {"N": N, "NE": NE, "E": E, "SE": SE, "S": S, "SW": SW, "W": W, "NW": NW},
            "masks": {str(m): coords[m] for m in BLOB_47},
            "usage": "احسب قناع الجيران الثمانية للخلية، مرره بـ canonical_blob_mask، وخذ البلاطة من masks"}
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA"), meta


def pick_tile(meta: dict, raw_mask: int) -> list[int]:
    return meta["masks"][str(canonical_blob_mask(raw_mask))]


# ===== Normal map (إضاءة 2D) =====
_SCHARR_X = np.array([[-3, 0, 3], [-10, 0, 10], [-3, 0, 3]], np.float32) / 32.0
_SCHARR_Y = _SCHARR_X.T


def _corr(img: np.ndarray, k: np.ndarray, wrap: bool) -> np.ndarray:
    pad = np.pad(img, 1, mode="wrap" if wrap else "edge")
    h, w = img.shape
    out = np.zeros_like(img)
    for dy in range(3):
        for dx in range(3):
            out += k[dy, dx] * pad[dy:dy + h, dx:dx + w]
    return out


def _distance_inside(mask: np.ndarray, steps: int) -> np.ndarray:
    """بعد تقريبي (بالبكسل) عن حافة الشكل، بتآكل متكرر (بدون scipy)."""
    d = np.zeros(mask.shape, np.float32)
    cur = mask.copy()
    for _ in range(steps):
        if not cur.any():
            break
        d += cur
        nb = cur.copy()
        nb[1:] &= cur[:-1]; nb[:-1] &= cur[1:]; nb[:, 1:] &= cur[:, :-1]; nb[:, :-1] &= cur[:, 1:]
        cur = nb
    return d


def normal_map(img: Image.Image, strength: float = 1.0, tile: bool = False, invert_y: bool = False, bevel: int = 6) -> tuple[Image.Image, Image.Image]:
    """صورة ← (خريطة عمودية RGB، خريطة ارتفاع). الارتفاع = انتفاخ من الحافة (الشكل) + تفاصيل الإضاءة (اللوما)."""
    rgba = np.asarray(img.convert("RGBA")).astype(np.float32) / 255.0
    alpha = rgba[..., 3]
    fg = alpha > 0.1
    luma = 0.299 * rgba[..., 0] + 0.587 * rgba[..., 1] + 0.114 * rgba[..., 2]
    if tile or fg.all():
        height = luma
    else:
        shape = np.clip(_distance_inside(fg, bevel) / max(1, bevel), 0, 1)
        height = np.sqrt(shape) * 0.8 + luma * 0.2 * fg
    dx, dy = _corr(height, _SCHARR_X, tile), _corr(height, _SCHARR_Y, tile)
    s = strength * 3.2
    nx, ny, nz = -dx * s, (-dy if invert_y else dy) * s, np.ones_like(dx)
    ln = np.sqrt(nx * nx + ny * ny + nz * nz)
    nx, ny, nz = nx / ln, ny / ln, nz / ln
    if not tile:
        nx, ny, nz = np.where(fg, nx, 0), np.where(fg, ny, 0), np.where(fg, nz, 1)
    rgb = np.stack([(nx * 0.5 + 0.5), (ny * 0.5 + 0.5), (nz * 0.5 + 0.5)], 2)
    nimg = Image.fromarray(np.clip(np.rint(rgb * 255), 0, 255).astype(np.uint8), "RGB")
    himg = Image.fromarray(np.clip(height * 255, 0, 255).astype(np.uint8), "L")
    return nimg, himg


def lit_preview(img: Image.Image, nmap: Image.Image, light=(0.6, -0.5, 0.8), ambient: float = 0.35) -> Image.Image:
    """معاينة الإضاءة: ضوء اتجاهي على الخريطة العمودية حتى تشوف الأثر."""
    base = np.asarray(img.convert("RGBA")).astype(np.float32)
    n = np.asarray(nmap.convert("RGB")).astype(np.float32) / 127.5 - 1.0
    L = np.array(light, np.float32); L /= np.linalg.norm(L)
    lam = np.clip((n * L).sum(2), 0, 1)
    out = base.copy()
    out[..., :3] = base[..., :3] * np.clip(ambient + (1 - ambient) * lam, 0, 1.3)[..., None]
    return Image.fromarray(np.clip(out, 0, 255).astype(np.uint8), "RGBA")


# ===== مرصوص الأطلس (Shelf packing) =====
def _trim(im: Image.Image) -> tuple[Image.Image, tuple[int, int, int, int]]:
    bb = im.getbbox()
    if bb is None:
        return im.crop((0, 0, 1, 1)), (0, 0, 1, 1)
    return im.crop(bb), bb


def pack_atlas(images: list[tuple[str, Image.Image]], max_size: int = 2048, padding: int = 2, trim: bool = True) -> tuple[Image.Image, dict]:
    """يرص صور (أسماء + صور) بأطلس وحد مربع بقوة 2، ويرجع JSON بصيغة TexturePacker (hash) يقراها Phaser/Pixi/Godot."""
    items = []
    for name, im in images:
        im = im.convert("RGBA")
        src = im.size
        t, bb = _trim(im) if trim else (im, (0, 0, im.width, im.height))
        items.append((name, t, bb, src))
    items.sort(key=lambda x: -x[1].height)
    size = 64
    while size <= max_size:
        x = y = shelf = 0
        placed = {}
        ok = True
        for name, t, bb, src in items:
            w, h = t.width + padding, t.height + padding
            if w > size:
                ok = False; break
            if x + w > size:
                x, y, shelf = 0, y + shelf, 0
            if y + h > size:
                ok = False; break
            placed[name] = (x, y); x += w; shelf = max(shelf, h)
        if ok:
            break
        size *= 2
    else:
        raise ValueError(f"الصور ما تنرص بأطلس {max_size}×{max_size}")
    atlas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    frames = {}
    used = 0
    for name, t, bb, src in items:
        px, py = placed[name]
        atlas.paste(t, (px, py))
        used += t.width * t.height
        frames[name] = {"frame": {"x": px, "y": py, "w": t.width, "h": t.height}, "rotated": False, "trimmed": bb != (0, 0, src[0], src[1]),
                        "spriteSourceSize": {"x": bb[0], "y": bb[1], "w": t.width, "h": t.height}, "sourceSize": {"w": src[0], "h": src[1]}}
    meta = {"frames": frames, "meta": {"app": "Shakhbat Studio", "version": "1.0", "image": "atlas.png", "format": "RGBA8888",
                                        "size": {"w": size, "h": size}, "scale": "1", "fill": round(used / (size * size), 3)}}
    return atlas, meta


# ===== تصدير مستند البكسل لمحركات الألعاب =====
def _hex(c: str) -> tuple[int, int, int, int]:
    c = c.lstrip("#")
    if len(c) == 6:
        c += "ff"
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4, 6))


def pixel_frames(doc_json: dict) -> tuple[list[Image.Image], list[int], str, float]:
    """مستند بكسل شخبط ← (صور الإطارات بالحجم الحقيقي، مدة كل إطار، الاسم، fps) بنفس محرك البكسل."""
    from app import pixel
    doc = pixel.PixelDoc.from_json(doc_json)
    if not doc.frames:
        raise ValueError("المستند ما بيه إطارات")
    ims = [pixel.frame_image(doc, i, scale=1, grid=False, bg=None).convert("RGBA") for i in range(len(doc.frames))]
    return ims, [int(f["ms"]) for f in doc.frames], doc.name or "sprite", float(getattr(doc, "fps", 8) or 8)


def aseprite_sheet(frames: list[Image.Image], name: str, durations_ms: list[int], tags: list[dict] | None = None) -> tuple[Image.Image, dict]:
    """ورقة أفقية + JSON بصيغة Aseprite (Array) — تنقرا بـAseprite وPhaser وGodot (بإضافات) وUnity (بإضافات)."""
    w, h = frames[0].size
    sheet = Image.new("RGBA", (w * len(frames), h), (0, 0, 0, 0))
    arr = []
    for i, f in enumerate(frames):
        sheet.paste(f, (i * w, 0))
        arr.append({"filename": f"{name} {i}.aseprite", "frame": {"x": i * w, "y": 0, "w": w, "h": h}, "rotated": False, "trimmed": False,
                    "spriteSourceSize": {"x": 0, "y": 0, "w": w, "h": h}, "sourceSize": {"w": w, "h": h},
                    "duration": int(durations_ms[i] if i < len(durations_ms) else 100)})
    meta = {"frames": arr, "meta": {"app": "Shakhbat Studio (Aseprite JSON)", "version": "1.3", "image": f"{name}.png", "format": "RGBA8888",
                                    "size": {"w": sheet.width, "h": h}, "scale": "1",
                                    "frameTags": tags or [{"name": "default", "from": 0, "to": len(frames) - 1, "direction": "forward"}]}}
    return sheet, meta


def godot_spriteframes(name: str, w: int, h: int, n: int, fps: float) -> str:
    """ملف SpriteFrames (.tres) لـGodot 4 يقص الورقة الأفقية لإطارات (AtlasTexture لكل إطار)."""
    lines = [f'[gd_resource type="SpriteFrames" load_steps={n + 2} format=3]', "",
             f'[ext_resource type="Texture2D" path="res://{name}.png" id="1"]', ""]
    for i in range(n):
        lines += [f'[sub_resource type="AtlasTexture" id="f{i}"]', 'atlas = ExtResource("1")', f"region = Rect2({i * w}, 0, {w}, {h})", ""]
    frames = ", ".join('{"duration": 1.0, "texture": SubResource("f%d")}' % i for i in range(n))
    lines += ["[resource]", 'animations = [{', f'"frames": [{frames}],', '"loop": true,', f'"name": &"{name}",', f'"speed": {float(fps)}', "}]", ""]
    return "\n".join(lines)


def png_bytes(im: Image.Image) -> bytes:
    b = io.BytesIO(); im.save(b, "PNG"); return b.getvalue()


def dumps(o) -> str:
    return json.dumps(o, ensure_ascii=False, indent=1)
