import json, math
d=json.load(open('pose.json')); F=d['frames']; W,H=720,1280
def P(p,i): return (p[i][0]*W, p[i][1]*H)
def ang(a,b): return math.degrees(math.atan2(b[1]-a[1], b[0]-a[0]))
def mid(a,b): return ((a[0]+b[0])/2,(a[1]+b[1])/2)
def dist(a,b): return math.hypot(a[0]-b[0],a[1]-b[1])
rows=[]
for p in F:
    sh_l,sh_r,el_l,el_r,wr_l,wr_r=P(p,11),P(p,12),P(p,13),P(p,14),P(p,15),P(p,16)
    hip=mid(P(p,23),P(p,24)); shm=mid(sh_l,sh_r); ear_l,ear_r,nose=P(p,7),P(p,8),P(p,0)
    ank=mid(P(p,27),P(p,28)); height=dist(nose,ank)
    em=mid(ear_l,ear_r); ed=max(dist(ear_l,ear_r),1)
    rows.append(dict(lu=ang(sh_l,el_l), lf=ang(el_l,wr_l), ru=ang(sh_r,el_r), rf=ang(el_r,wr_r),
        roll=(ang(ear_r,ear_l) if ed>0.28*dist(sh_l,sh_r) else ang(sh_r,sh_l)), yaw=max(-0.7,min(0.7,(nose[0]-shm[0])/max(dist(sh_l,sh_r),1))), pitch=max(-0.6,min(0.6,(nose[1]-em[1])/max(dist(sh_l,sh_r),1)*3)),
        sroll=ang(sh_r,sh_l), syaw=(p[11][2]-p[12][2]), swidth=dist(sh_l,sh_r)/max(dist(shm,hip),1),
        hipx=hip[0], hipy=hip[1], height=height, lean=ang(hip,shm)+90))
# shot cut: a big jump in the figure height or hip position between consecutive frames
cuts=[0,len(rows)]
print('cuts', cuts)
# light smoothing of angles (unwrap first)
def unwrap(key):
    prev=None
    for r in rows:
        v=r[key]
        if prev is not None:
            while v-prev>180: v-=360
            while v-prev<-180: v+=360
        r[key]=v; prev=v
for r in rows:
    for k in ['roll','sroll']:
        while r[k]>180: r[k]-=360
        while r[k]<-180: r[k]+=360
for k in ['lu','lf','ru','rf','roll','sroll','lean']: unwrap(k)
keys=list(rows[0].keys()); sm=[]
for i in range(len(rows)):
    lo,hi=max(0,i-1),min(len(rows),i+2)
    sm.append({k:(sum(rows[j][k] for j in range(lo,hi))/(hi-lo)) for k in keys})
# per-shot baselines for position
out=[]
for s in range(len(cuts)-1):
    a,b=cuts[s],cuts[s+1]
    if b-a<1: continue
    bx=sum(r['hipx'] for r in sm[a:b])/(b-a); by=min(r['hipy'] for r in sm[a:b]); hh=sum(r['height'] for r in sm[a:b])/(b-a); sw=max(r['swidth'] for r in sm[a:b])
    for i in range(a,b):
        r=dict(sm[i]); r['shot']=s; r['dx']=(r['hipx']-bx)/hh; r['dy']=(r['hipy']-by)/hh; r['turn']=1-r['swidth']/sw; out.append(r)
cols=['shot','lu','lf','ru','rf','roll','yaw','pitch','sroll','syaw','turn','dx','dy','lean']
open('tracks.csv','w').write('\n'.join(' '.join(f'{r[c]:.4f}' for c in cols) for r in out))
for i in range(0,len(out),25): print(i, ' '.join(f'{c}={out[i][c]:.2f}' for c in cols))
