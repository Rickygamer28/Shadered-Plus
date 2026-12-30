import numpy as np, cv2, sys
d=np.load('/tmp/catmesh.npz'); pos=d['pos']; uv=d['uv']; idx=d['idx'].reshape(-1,3)
coats=np.load('/tmp/coats.npz')
def render(tex, yaw, S=300):
    th=np.radians(yaw); c,s=np.cos(th),np.sin(th)
    X=pos[:,0]*c+pos[:,2]*s; Z=-pos[:,0]*s+pos[:,2]*c; Y=pos[:,1]
    # tilt down a bit
    tl=np.radians(15); Y2=Y*np.cos(tl)-Z*np.sin(tl); Z2=Y*np.sin(tl)+Z*np.cos(tl)
    sc=S/75.0; px=(X*sc+S/2); py=(S*0.62-Y2*sc)
    img=np.full((S,S,3),40,np.uint8); zb=np.full((S,S),-1e9)
    H,W=tex.shape[:2]
    for t in idx:
        x=px[t]; y=py[t]; z=Z2[t]
        x0=int(max(0,np.floor(x.min()))); x1=int(min(S-1,np.ceil(x.max()))); y0=int(max(0,np.floor(y.min()))); y1=int(min(S-1,np.ceil(y.max())))
        if x1<x0 or y1<y0: continue
        den=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
        if abs(den)<1e-9: continue
        gx,gy=np.meshgrid(np.arange(x0,x1+1)+0.5,np.arange(y0,y1+1)+0.5)
        a=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/den; b=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/den; cc=1-a-b
        m=(a>=0)&(b>=0)&(cc>=0)
        if not m.any(): continue
        zz=a*z[0]+b*z[1]+cc*z[2]
        ys,xs=np.nonzero(m); ys+=y0; xs+=x0; zz=zz[m]
        sel=zz>zb[ys,xs]
        ys,xs,zz=ys[sel],xs[sel],zz[sel]
        if len(ys)==0: continue
        aa,bb,c3=a[m][sel],b[m][sel],cc[m][sel]
        u=aa*uv[t[0],0]+bb*uv[t[1],0]+c3*uv[t[2],0]; v=aa*uv[t[0],1]+bb*uv[t[1],1]+c3*uv[t[2],1]
        tx=np.clip((u*W).astype(int),0,W-1); ty=np.clip((v*H).astype(int),0,H-1)
        img[ys,xs]=tex[ty,tx]; zb[ys,xs]=zz
    return img
names=sys.argv[1].split(',') if len(sys.argv)>1 else ['base']+list(coats.keys())
base=cv2.imread('/tmp/oiia_cat_rigged_tex.png')
rows=[]
for n in names:
    t=base if n=='base' else coats[n]
    rows.append(np.hstack([render(t,30),render(t,150)]))
out=np.vstack([np.hstack(rows[i:i+3]) if i+3<=len(rows) else np.hstack(rows[i:]+[np.zeros_like(rows[0])]*(3-len(rows[i:]))) for i in range(0,len(rows),3)])
cv2.imwrite('/tmp/coats_render.png',out)
