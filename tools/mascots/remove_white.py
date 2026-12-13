"""إزالة الخلفية البيضاء من إطارات الدمية والسيف دون لمس الحركة.

الطريقة: كل بكسل قريب من الأبيض ومتصل بحافة الإطار يُعدّ خلفية (فالأبيض داخل الشخصية، كبياض العين، يبقى).
عند الحافة تُحسب شفافية ناعمة من درجة البياض، ثم يُزال الأبيض من لون البكسل (un-premultiply) حتى لا تظهر هالة بيضاء.
الظل الرمادي تحت الشخصية ليس أبيض فيبقى كما هو. لا تُضاف أي مؤثرات.

الاستخدام: python3 -I remove_white.py <مجلد_الإطارات_الداخل> <مجلد_الإطارات_الخارج>
"""
import sys
from pathlib import Path

import numpy as np
from PIL import Image
from scipy import ndimage

HARD = 238   # فوق هذا في كل القنوات = أبيض صريح (خلفية إن اتصل بالحافة)
SOFT = 110   # حلقة الحافة: البكسل الفاتح فيها مزيج بين الخط الأسود والأبيض


def process(src: Path, dst: Path) -> None:
    rgb = np.asarray(Image.open(src).convert("RGB")).astype(np.float32)
    lo = rgb.min(axis=2)
    white = lo >= HARD
    lab, _ = ndimage.label(white)
    edge = np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))
    bg = np.isin(lab, edge[edge > 0])
    # الحافة: بكسلات قريبة من الخلفية (حلقة بعرض 2) وفاتحة
    ring = ndimage.binary_dilation(bg, iterations=2) & ~bg
    alpha = np.full(lo.shape, 255.0, np.float32)
    alpha[bg] = 0.0
    soft = ring & (lo > SOFT)
    # الحدود في الرسمتين خط أسود، فبكسل الحافة = أسود بشفافية (255-الفاتحية)/255
    a = (255.0 - lo[soft]) / 255.0
    alpha[soft] = np.clip(a, 0.0, 1.0) * 255.0
    # إزالة الأبيض من لون الحافة: c = (c - (1-a)*255) / a
    af = (alpha / 255.0)[..., None]
    out = rgb.copy()
    m = (af[..., 0] > 0.02) & (af[..., 0] < 0.999)
    out[m] = np.clip((rgb[m] - (1.0 - af[m]) * 255.0) / af[m], 0, 255)
    rgba = np.dstack([out, alpha]).astype(np.uint8)
    rgba[alpha == 0] = 0
    Image.fromarray(rgba, "RGBA").save(dst)


def main() -> None:
    src, dst = Path(sys.argv[1]), Path(sys.argv[2])
    dst.mkdir(parents=True, exist_ok=True)
    files = sorted(src.glob("*.png"))
    for f in files:
        process(f, dst / f.name)
    print(f"done {len(files)} frames")


if __name__ == "__main__":
    main()
