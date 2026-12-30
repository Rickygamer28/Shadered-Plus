import sys; sys.path.insert(0,'/tmp')
import numpy as np, cv2
from gk_parse import load
j,acc=load('/tmp/gecko_in/gecko.glb')
p=j['meshes'][0]['primitives'][0]
pos=acc(p['attributes']['POSITION']); nor=acc(p['attributes']['NORMAL']); uv=acc(p['attributes']['TEXCOORD_0']); idx=acc(p['indices']).ravel()
jo=acc(p['attributes']['JOINTS_0']); we=acc(p['attributes']['WEIGHTS_0'])
sk=j['skins'][0]; names=[j['nodes'][k]['name'] for k in sk['joints']]
def grp(pref): return [i for i,n in enumerate(names) if n.startswith(pref)]
G={'tail':grp('tail'),'head':grp('head')+grp('throat'),'legs':grp('leg')+grp('foot')+grp('toe'),'spine':grp('spine')}
vw={}
for k,ids in G.items():
    w=np.zeros(len(pos))
    for c in range(4): w+=np.where(np.isin(jo[:,c],ids),we[:,c],0)
    vw[k]=w
R=512
P=np.zeros((R,R,3)); N=np.zeros((R,R,3)); Wt={k:np.zeros((R,R)) for k in G}; C=np.zeros((R,R))
U=uv[:,0]*R; V=uv[:,1]*R
for t in idx.reshape(-1,3):
    x=U[t]; y=V[t]
    x0=int(max(0,np.floor(x.min()))); x1=int(min(R-1,np.ceil(x.max()))); y0=int(max(0,np.floor(y.min()))); y1=int(min(R-1,np.ceil(y.max())))
    if x1<x0 or y1<y0: continue
    den=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
    if abs(den)<1e-12: continue
    gx,gy=np.meshgrid(np.arange(x0,x1+1)+0.5,np.arange(y0,y1+1)+0.5)
    a=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/den; b=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/den; c=1-a-b
    m=(a>=-0.03)&(b>=-0.03)&(c>=-0.03)
    if not m.any(): continue
    ys,xs=np.nonzero(m); ys+=y0; xs+=x0; aa=a[m][:,None]; bb=b[m][:,None]; cc=c[m][:,None]
    P[ys,xs]+=aa*pos[t[0]]+bb*pos[t[1]]+cc*pos[t[2]]; N[ys,xs]+=aa*nor[t[0]]+bb*nor[t[1]]+cc*nor[t[2]]
    for k in G: Wt[k][ys,xs]+=(aa[:,0]*vw[k][t[0]]+bb[:,0]*vw[k][t[1]]+cc[:,0]*vw[k][t[2]])
    C[ys,xs]+=1
ok=C>0; P[ok]/=C[ok][:,None]; N[ok]/=C[ok][:,None]
for k in G: Wt[k][ok]/=C[ok]
np.savez('/tmp/gk_uv.npz',P=P,N=N,ok=ok,**Wt)
print(ok.mean(), P[ok].min(0), P[ok].max(0))
