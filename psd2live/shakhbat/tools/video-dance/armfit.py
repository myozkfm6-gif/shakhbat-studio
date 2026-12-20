# يبني جدول (عضد، ساعد) → زاوية العضد وزاوية الساعد بالصورة، من قياس الدمية الحقيقي
import numpy as np, math, sys, json
out={}
for side in 'LR':
    G=[l.split() for l in open(sys.argv[1]+f'/grid{side}.txt')]
    A=np.array([float(g[0]) for g in G]); B=np.array([float(g[1]) for g in G])
    V=np.array([[float(x) for x in g[2:]] for g in G]).reshape(len(G),-1,2)
    rest=V[(A==0)&(B==0)][0]
    S_i=np.argsort(np.linalg.norm(V-rest,axis=2).mean(0))[:6]; S=rest[S_i].mean(0)
    d=np.linalg.norm(rest-S,axis=1)
    # تباين كل نقطة مع الساعد عند كل عضد
    varB=np.zeros(len(rest))
    for a in np.unique(A):
        m=A==a; varB+=np.linalg.norm(V[m]-V[m].mean(0),axis=2).mean(0)
    far=np.where(d>0.3*d.max())[0]
    E_i=far[np.argsort(varB[far])[:4]]
    T_i=np.argsort(-d)[:4]
    E=V[:,E_i].mean(1); T=V[:,T_i].mean(1); Sv=V[:,S_i].mean(1)
    up=np.degrees(np.arctan2(E[:,1]-Sv[:,1],E[:,0]-Sv[:,0])); fo=np.degrees(np.arctan2(T[:,1]-E[:,1],T[:,0]-E[:,0]))
    print(side,'S',S.round(0),'E rest',rest[E_i].mean(0).round(0),'T rest',rest[T_i].mean(0).round(0),'|SE|',round(float(np.linalg.norm(rest[E_i].mean(0)-S)),0))
    for a,b in [(0,0),(60,0),(150,0),(150,90),(150,-90),(0,90)]:
        k=np.where((A==a)&(B==b))[0][0]; print('  ',a,b,'up',round(up[k]),'fore',round(fo[k]))
    # طول الذراع (كتف→كوع + كوع→يد) نسبةً للوقفة: أكبر من 1 يعني الذراع انمطّت
    ln=(np.linalg.norm(E-Sv,axis=1)+np.linalg.norm(T-E,axis=1)); rl=ln[(A==0)&(B==0)][0]
    # الامتداد الكلي للجلد: أبعد نقطة بالقطعة عن الكتف
    ext=np.linalg.norm(V-Sv[:,None,:],axis=2).max(1); re=ext[(A==0)&(B==0)][0]
    st=np.maximum(ln/rl, ext/re)
    print('  stretch max',st.max().round(2),'ok poses',int((st<1.04).sum()),'/',len(st))
    out[side]=dict(A=A.tolist(),B=B.tolist(),up=up.tolist(),fo=fo.tolist(),st=st.tolist())
json.dump(out,open(sys.argv[1]+'/armtab.json','w'))
