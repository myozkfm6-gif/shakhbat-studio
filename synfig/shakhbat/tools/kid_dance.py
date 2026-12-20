"""رقصة لـ«الطفل» من أمثلة سينفيغ الأصلية: يعدّل ملف .sif نفسه بطبقات سينفيغ حقيقية (rotate / translate)
داخل مجموعات الرسمة، بدون أي صور جاهزة. يشيل الكيس الأزرق من الإيد البعيدة.
الاستعمال: python kid_dance.py prologue_kid.sif kid_dance.sif"""
import sys, math, copy
import xml.etree.ElementTree as ET

SRC, OUT = sys.argv[1], sys.argv[2]
FPS, SECONDS = 24, 12.0
tree = ET.parse(SRC); root = tree.getroot()
root.set('end-time', f'{int(SECONDS)}s 0f')
# اللوحات الداخلية مكتوب بيها end-time="0f" فالوقت داخلها يبقى واقف؛ نخليها بطول الرقصة
for c in root.iter('canvas'):
    if c.get('end-time') is not None: c.set('end-time', f'{int(SECONDS)}s')
yc = [c for c in root.find('defs').findall('canvas') if c.get('id') == 'YoungChild'][0]

def inner(layer):
    return [q for q in layer.findall('param') if q.get('name') == 'canvas'][0].find('canvas')
def by_desc(desc):
    return [l for l in yc.findall('layer') if l.get('desc') == desc][0]

# ---- الحركة: دوال زمنية (ثانية) ترجع درجات أو وحدات ----
def ease(x): x = max(0., min(1., x)); return x * x * (3 - 2 * x)
def seg(t, a, b): return ease((t - a) / (b - a))
def sn(t, period, ph=0.): return math.sin(2 * math.pi * (t / period + ph))
def beat(t): return (t / 0.5) % 1.0                       # 120 نبضة بالدقيقة
def hop(t): return math.sin(math.pi * beat(t)) ** 2       # نطّة بكل نبضة

def w(t):  # أوزان الفقرات الأربع (تداخل 0.4 ث)
    a = 1 - seg(t, 2.8, 3.2); b = seg(t, 2.8, 3.2) * (1 - seg(t, 5.8, 6.2))
    c = seg(t, 5.8, 6.2) * (1 - seg(t, 8.8, 9.2)); d = seg(t, 8.8, 9.2)
    return a, b, c, d

def arm(t):   # الإيد القريبة من الكتف: سالب = لگدام (جهة وجهه)
    a, b, c, d = w(t)
    pump = -25 - 30 * (0.5 + 0.5 * sn(t, 0.5))            # 1) يضرب بإيده على الإيقاع
    swing = 30 * sn(t, 1.0)                                 # 2) يمرجح ويا الدبچات
    wave = -118 + 14 * sn(t, 0.5)                           # 3) إيده مرفوعة گدام وجهه ويلوّح
    finale = -40 - 85 * seg(t, 11.0, 11.4)                  # 4) قفزات، وبالأخير إيده مرفوعة
    return a * pump + b * swing + c * wave + d * (finale + (1 - seg(t, 11.0, 11.4)) * 30 * sn(t, 0.5))
def hand(t):  # الكف من الرسغ
    a, b, c, d = w(t)
    return a * 15 * sn(t, 0.5) + b * 10 * sn(t, 1.0) + c * 35 * sn(t, 0.25) + d * 20 * sn(t, 0.5)
def far_hand(t):
    return 12 * sn(t, 1.0, 0.25) + 18 * seg(t, 5.8, 6.2) * (1 - seg(t, 8.8, 9.2)) * sn(t, 0.5)
def head(t):  # موجب = يرفع راسه لفوگ
    a, b, c, d = w(t)
    return a * 8 * sn(t, 0.5) + b * 5 * sn(t, 1.0) + c * (10 + 6 * sn(t, 1.0)) + d * (6 * sn(t, 0.5) + 8 * seg(t, 11.0, 11.4))
def leg_near(t):  # سالب = يرفس لگدام (جهة وجهه)
    a, b, c, d = w(t)
    kick = 28 * max(0., sn(t, 1.0))                         # يرفس بنبضة ويرجع
    return -(a * 4 * sn(t, 1.0) + b * kick + c * 6 * sn(t, 1.0) + d * 14 * hop(t))
def leg_far(t):
    a, b, c, d = w(t)
    kick = 28 * max(0., sn(t, 1.0, 0.5))
    return -(a * -4 * sn(t, 1.0) + b * kick + c * -6 * sn(t, 1.0) + d * -10 * hop(t))
def lift(t):  # نطّة الجسم كله (وحدات سينفيغ)
    a, b, c, d = w(t)
    jump = 0.42 * hop(t) * (1 - seg(t, 11.0, 11.4))
    return a * 0.05 * hop(t) + b * 0.16 * hop(t) + c * 0.06 * hop(t) + d * jump
def lean(t):  # ميلان الجسم كله حول القدمين
    a, b, c, d = w(t)
    return a * 3 * sn(t, 1.0) + b * -4 * hop(t) + c * 4 * sn(t, 2.0) + d * 3 * sn(t, 1.0)

# ---- طبقات سينفيغ ----
def waypoints(kind, fn):
    an = ET.Element('animated', type=kind)
    n = int(SECONDS * FPS)
    for f in range(0, n + 1):
        t = f / FPS
        wp = ET.SubElement(an, 'waypoint', time=f'{f / FPS:.6f}s', before='linear', after='linear')
        if kind == 'angle': ET.SubElement(wp, 'angle', value=f'{fn(t):.3f}')
        else:
            v = ET.SubElement(wp, 'vector'); x, y = fn(t)
            ET.SubElement(v, 'x').text = f'{x:.5f}'; ET.SubElement(v, 'y').text = f'{y:.5f}'
    return an
def vec(x, y):
    v = ET.Element('vector'); ET.SubElement(v, 'x').text = f'{x:.5f}'; ET.SubElement(v, 'y').text = f'{y:.5f}'; return v
def rotate_layer(desc, pivot, fn):
    l = ET.Element('layer', type='rotate', active='true', version='0.1', desc=desc)
    p = ET.SubElement(l, 'param', name='origin'); p.append(vec(*pivot))
    p = ET.SubElement(l, 'param', name='amount'); p.append(waypoints('angle', fn))
    return l
def translate_layer(desc, fn):
    l = ET.Element('layer', type='translate', active='true', version='0.1', desc=desc)
    p = ET.SubElement(l, 'param', name='origin'); p.append(waypoints('vector', fn))
    return l
def group(desc, layers):
    g = ET.Element('layer', type='PasteCanvas', active='true', version='0.1', desc=desc)
    for name, val in [('z_depth', '0'), ('amount', '1')]:
        p = ET.SubElement(g, 'param', name=name); ET.SubElement(p, 'real', value=val)
    p = ET.SubElement(g, 'param', name='blend_method'); ET.SubElement(p, 'integer', value='0')
    p = ET.SubElement(g, 'param', name='origin'); p.append(vec(0, 0))
    p = ET.SubElement(g, 'param', name='canvas'); c = ET.SubElement(p, 'canvas')
    for l in layers: c.append(l)
    p = ET.SubElement(g, 'param', name='zoom'); ET.SubElement(p, 'real', value='0')
    p = ET.SubElement(g, 'param', name='time_offset'); ET.SubElement(p, 'time', value='0s')
    p = ET.SubElement(g, 'param', name='children_lock'); ET.SubElement(p, 'bool', value='false')
    return g

# 1) شيل الكيس من الإيد البعيدة
yc.remove(by_desc('Bag'))

# 2) الرجلين: كل رجل ويا بسطالها بمجموعة وحدة تدور من الورك (طبقات متجاورة، فترتيب الرسم يبقى نفسه)
layers = yc.findall('layer')
def idx(desc): return [i for i, l in enumerate(layers) if l.get('desc') == desc][0]
far = layers[idx('Right Boot Region'): idx('Right Boot Mask Outline') + 1]
near = layers[idx('Left Boot Sole Region'): idx('Left Boot Mask Outline') + 1]
for l in far + near: yc.remove(l)
pos_far = idx('Right Boot Region'); g_far = group('Far Leg (dance)', far + [rotate_layer('far hip', (0.05, -1.75), leg_far)])
yc.insert(pos_far, g_far)
layers = yc.findall('layer')
pos_near = [i for i, l in enumerate(layers) if l is g_far][0] + 1
yc.insert(pos_near, group('Near Leg (dance)', near + [rotate_layer('near hip', (0.25, -1.75), leg_near)]))

# 3) الإيد القريبة من الكتف، وكفها من الرسغ؛ الإيد البعيدة؛ الراس من الرقبة
inner(by_desc('Left Arm')).append(rotate_layer('shoulder', (0.42, 1.0), arm))
la = inner(by_desc('Left Arm'))
hand_pc = [l for l in la.findall('layer') if l.get('type') == 'PasteCanvas'][0]
lh = [l for l in inner(hand_pc).findall('layer') if l.get('desc') == 'Left Hand'][0]
inner(lh).append(rotate_layer('wrist', (0.28, -0.85), hand))
inner(by_desc('Right Hand')).append(rotate_layer('far wrist', (-0.75, 0.15), far_hand))
inner(by_desc('Head')).append(rotate_layer('neck', (0.05, 1.7), head))

# 4) الجسم كله: ميلان حول القدمين ونطّة (فوق كل طبقات الطفل وتحت الظل والتدرج)
layers = yc.findall('layer')
top = idx('Neck Scarf Front') if False else [i for i, l in enumerate(layers) if l.get('desc') == 'Neck Scarf Front'][0] + 1
yc.insert(top, rotate_layer('body lean', (0.1, -3.4), lean))
yc.insert(top + 1, translate_layer('body hop', lambda t: (0.0, lift(t))))

tree.write(OUT, encoding='UTF-8', xml_declaration=True)
print('ok', OUT)
