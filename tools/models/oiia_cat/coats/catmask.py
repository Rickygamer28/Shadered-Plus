import numpy as np, cv2
d=np.load('/tmp/catmesh.npz'); pos=d['pos']; uv=d['uv']; jo=d['jo'].astype(int); we=d['we']; idx=d['idx']; names=list(d['names'])
R=512
NB=len(names)
W=np.zeros((R,R,NB),np.float32); P=np.zeros((R,R,3),np.float32); C=np.zeros((R,R),np.float32)
bw=np.zeros((len(pos),NB),np.float32)
for k in range(4):
    np.add.at(bw,(np.arange(len(pos)),jo[:,k]),we[:,k])
tris=idx.reshape(-1,3)
U=uv[:,0]*R; V=uv[:,1]*R  # glTF uv: v down from top (image row) 
for t in tris:
    x=U[t]; y=V[t]
    x0=int(max(0,np.floor(x.min()))); x1=int(min(R-1,np.ceil(x.max()))); y0=int(max(0,np.floor(y.min()))); y1=int(min(R-1,np.ceil(y.max())))
    if x1<x0 or y1<y0: continue
    gx,gy=np.meshgrid(np.arange(x0,x1+1)+0.5,np.arange(y0,y1+1)+0.5)
    den=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
    if abs(den)<1e-9: continue
    a=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/den
    bb=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/den
    c=1-a-bb
    m=(a>=-0.02)&(bb>=-0.02)&(c>=-0.02)
    if not m.any(): continue
    ys,xs=np.nonzero(m); ys=ys+y0; xs=xs+x0
    aa=a[m][:,None]; b2=bb[m][:,None]; cc=c[m][:,None]
    W[ys,xs]+= aa*bw[t[0]]+b2*bw[t[1]]+cc*bw[t[2]]
    P[ys,xs]+= aa*pos[t[0]]+b2*pos[t[1]]+cc*pos[t[2]]
    C[ys,xs]+=1
ok=C>0
W[ok]/=C[ok][:,None]; P[ok]/=C[ok][:,None]
# fill holes by dilation of nearest valid
mask=ok.astype(np.uint8)
for it in range(12):
    for arr in (W,P):
        pass
np.savez('/tmp/catuv.npz',W=W,P=P,ok=ok)
print(ok.mean())
