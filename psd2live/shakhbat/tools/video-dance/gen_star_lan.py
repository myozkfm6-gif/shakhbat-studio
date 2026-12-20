# رقصة الفيديو المرجعي على دمية «ستار لان» بعظامها الحقيقية (العضد/الساعد/الجذع/الركبة) فالأجزاء تبقى متصلة
import math, sys, json
import numpy as np
TAB=json.load(open(sys.argv[3]))
def dang(a,b): return (np.asarray(a)-b+180)%360-180
class Fit:
    # يختار قيم عظمتي الذراع الي تعطي نفس زاوية العضد والساعد بالفيديو، من جدول قياس الدمية الحقيقي
    def __init__(s,t): s.A=np.array(t['A']); s.B=np.array(t['B']); s.up=np.array(t['up']); s.fo=np.array(t['fo']); s.st=np.array(t['st']); s.p=None
    def __call__(s,lu,lf):
        c=dang(s.up,lu)**2+0.6*dang(s.fo,lf)**2+np.where(s.st>1.04,1e6,0)
        if s.p is not None: c=c+0.03*((s.A-s.p[0])**2+(s.B-s.p[1])**2)
        k=int(np.argmin(c)); s.p=(s.A[k],s.B[k]); return s.p
FL,FR=Fit(TAB['L']),Fit(TAB['R'])
rows=[list(map(float,l.split())) for l in open(sys.argv[1]) if l.strip()]
fps=24.
def wrap(a):
    while a>180: a-=360
    while a<-180: a+=360
    return a
def wup(a):
    # زاوية الكتف: نطاق العظمة [-90,150] فالذراع فوق الراس لازم تطلع ~170 مو -190
    a=wrap(a)
    return a+360 if a<-120 else a
def w90(a):
    a=wrap(a); return a-180 if a>90 else (a+180 if a<-90 else a)
cl=lambda v,lo,hi: max(lo,min(hi,v))
sn=lambda t,p,ph: math.sin(2*math.pi*(t/p+ph))
def seg(t,a,b): return cl((t-a)/(b-a),0,1)
names="ParamAngleZ ParamAngleX ParamAngleY ParamBodyAngleZ ParamBodyAngleX ParamBodyAngleY ParamBreath ParamEyeLOpen ParamEyeROpen ParamEyeBallX ParamMouthForm ParamMouthOpenY ParamBrowLY ParamBrowRY ParamArmLA ParamArmLB ParamHandL ParamArmRA ParamArmRB ParamHandR ParamSkelUpperBody ParamSkelCrouch ParamSkelWeight".split()
out=["p2ldance 1","# رقصة منقولة من فيديو مرجعي بالهيكل (MediaPipe) على عظام ستار لان، فريم بفريم","name رقصة الفيديو — ستار لان","fps 24","frame 720 1280","foot 641 1266","params "+" ".join(names)]
prev=None
for f,r in enumerate(rows):
    t=f/fps
    _,lu,lf,ru,rf,roll,yaw,pitch,sroll,syaw,turn,dx,dy,lean=r
    la,lb=FL(lu,lf); ra,rb=FR(ru,rf)
    laugh=seg(t,12.6,13.0)
    b=(t/3.1)%1*3.1; blink=1-abs(b/0.06-1) if b<0.12 else 0
    op=(1-blink)*(1-0.7*laugh)
    v=dict(ParamAngleZ=cl(-w90(roll),-30,30), ParamAngleX=cl(yaw*42,-30,30), ParamAngleY=cl(-(pitch-0.15)*40,-20,20),
      ParamBodyAngleZ=cl(-w90(sroll)*0.8,-10,10), ParamBodyAngleX=cl(min(turn,0.7)/0.7*10*(1 if syaw>=0 else -1),-10,10),
      ParamBodyAngleY=cl(-dy*60,-10,10), ParamBreath=0.5+0.5*sn(t,3,0), ParamEyeLOpen=op, ParamEyeROpen=op, ParamEyeBallX=cl(yaw*0.8,-1,1),
      ParamMouthForm=1., ParamMouthOpenY=0.12+laugh*(0.55+0.3*abs(sn(t,0.22,0))), ParamBrowLY=0.3*laugh, ParamBrowRY=0.3*laugh,
      ParamArmLA=la, ParamArmLB=lb, ParamHandL=cl(lb*0.15,-30,30), ParamArmRA=ra, ParamArmRB=rb, ParamHandR=cl(rb*0.15,-30,30),
      ParamSkelUpperBody=cl(-lean*0.8,-20,20), ParamSkelCrouch=cl((dy-0.035)*4,0,0.35), ParamSkelWeight=cl(dx*6,-1,1))
    out.append("f "+" ".join(f"{v[n]:.3f}" for n in names)+" 360 1236 0 0.72")
fr=[l.split() for l in out if l.startswith("f ")]
for col in [names.index(n)+1 for n in ["ParamArmLA","ParamArmLB","ParamArmRA","ParamArmRB"]]:
    v=[float(r[col]) for r in fr]
    for i in range(len(fr)): lo,hi=max(0,i-2),min(len(v),i+3); fr[i][col]=f"{sum(v[lo:hi])/(hi-lo):.3f}"
head=[l for l in out if not l.startswith("f ")]
out=head+[" ".join(r) for r in fr]
open(sys.argv[2],'w').write("\n".join(out)+"\n")
print(len(rows),'frames')
