# يقطّع مثال «العين» من سينفيغ (eye.sifz، GPL-3.0) لأجزاء بمحرك سينفيغ نفسه: تشغيل/إطفاء طبقاته الأصلية وإخراج كل جزء PNG.
# الاستعمال: ضع eye.sif (فك eye.sifz) بالمجلد الحالي ثم: python3 synfig_eye_parts.py
import xml.etree.ElementTree as ET, subprocess, sys, copy
SRC='eye.sif'
def top(root): return [c for c in root if c.tag=='layer']
def kids(layer):
    for p in layer:
        if p.tag=='param' and p.get('name')=='canvas':
            for cv in p:
                if cv.tag=='canvas': return [c for c in cv if c.tag=='layer']
    return []
def find(layers, desc):
    for l in layers:
        if l.get('desc')==desc: return l
def render(name, time, keep_top, tweak=None):
    t=ET.parse(SRC); r=t.getroot()
    for l in top(r):
        if l.get('desc') not in keep_top: l.set('active','false')
    if tweak: tweak(r)
    t.write(name+'.sif')
    subprocess.run(['synfig',name+'.sif','-t','png','-o',name+'.png','--time',time,'-w','960','-h','540'],check=True,capture_output=True)
    print('ok',name)
ALL=[l.get('desc') for l in top(ET.parse(SRC).getroot())]
SKIN=[d for d in ALL if d not in ('Eye',"Eyebrow (Don't open...)",'Solid Color (Pink?)')]
def eye_only(off):
    def f(r):
        eye=find(top(r),'Eye'); surf=find(kids(eye),'Eye Surface')
        for l in kids(eye)+kids(surf):
            if l.get('desc') in off or (l.get('desc') is None and 'nodesc' in off and l.get('type')=='SolidColor'): l.set('active','false')
    return f
T_OPEN='3s 12f'  # Eye Relax: عين مفتوحة ونظرة للأمام
render('sclera',T_OPEN,['Eye'],eye_only({'Iris & Pupil','Eye Highlights'}))
render('iris',T_OPEN,['Eye'],eye_only({'Back Shading','Veins','Spherical Shading','Eye Highlights','nodesc'}))
render('shine',T_OPEN,['Eye'],eye_only({'Back Shading','Veins','Spherical Shading','Iris & Pupil','nodesc','Clipping Rectangle'}))
for nm,tm in [('skin_open',T_OPEN),('skin_wide','13s'),('skin_half','3s'),('skin_closed','0s'),('skin_squint','11s')]:
    render(nm,tm,SKIN)
render('brow',T_OPEN,["Eyebrow (Don't open...)"])
render('full_open',T_OPEN,ALL)
