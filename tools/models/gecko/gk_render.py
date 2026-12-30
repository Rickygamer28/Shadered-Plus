import sys; sys.path.insert(0,'/tmp')
import numpy as np, cv2
from gk_parse import load
def render_mesh(prims, yaw, pitch=25, S=420, scale=None):
    img=np.full((S,S,3),45,np.uint8); zb=np.full((S,S),-1e9)
    th=np.radians(yaw); c,s=np.cos(th),np.sin(th); tl=np.radians(pitch)
    for pos,uv,idx,tex in prims:
        X=pos[:,0]*c+pos[:,2]*s; Z=-pos[:,0]*s+pos[:,2]*c; Y=pos[:,1]
        Y2=Y*np.cos(tl)-Z*np.sin(tl); Z2=Y*np.sin(tl)+Z*np.cos(tl)
        sc=scale or S/0.11; px=X*sc+S/2; py=S*0.55-Y2*sc
        H,W=tex.shape[:2]
        for t in idx.reshape(-1,3):
            x=px[t]; y=py[t]; z=Z2[t]
            x0=int(max(0,np.floor(x.min()))); x1=int(min(S-1,np.ceil(x.max()))); y0=int(max(0,np.floor(y.min()))); y1=int(min(S-1,np.ceil(y.max())))
            if x1<x0 or y1<y0: continue
            den=(y[1]-y[2])*(x[0]-x[2])+(x[2]-x[1])*(y[0]-y[2])
            if abs(den)<1e-12: continue
            gx,gy=np.meshgrid(np.arange(x0,x1+1)+0.5,np.arange(y0,y1+1)+0.5)
            a=((y[1]-y[2])*(gx-x[2])+(x[2]-x[1])*(gy-y[2]))/den; b=((y[2]-y[0])*(gx-x[2])+(x[0]-x[2])*(gy-y[2]))/den; cc=1-a-b
            m=(a>=0)&(b>=0)&(cc>=0)
            if not m.any(): continue
            zz=(a*z[0]+b*z[1]+cc*z[2])[m]; ys,xs=np.nonzero(m); ys+=y0; xs+=x0
            sel=zz>zb[ys,xs]; 
            if not sel.any(): continue
            ys,xs,zz=ys[sel],xs[sel],zz[sel]; aa,bb,c3=a[m][sel],b[m][sel],cc[m][sel]
            u=aa*uv[t[0],0]+bb*uv[t[1],0]+c3*uv[t[2],0]; v=aa*uv[t[0],1]+bb*uv[t[1],1]+c3*uv[t[2],1]
            img[ys,xs]=tex[np.clip((v*H).astype(int),0,H-1),np.clip((u*W).astype(int),0,W-1)]; zb[ys,xs]=zz
    return img
if __name__=='__main__':
    j,acc=load('/tmp/gecko_in/gecko.glb')
    texs=[cv2.imread(sys.argv[1] if len(sys.argv)>1 else '/tmp/gecko_in/gecko_body.png'),cv2.imread('/tmp/gecko_in/gecko_eye.png')]
    prims=[(acc(p['attributes']['POSITION']),acc(p['attributes']['TEXCOORD_0']),acc(p['indices']).ravel(),texs[i]) for i,p in enumerate(j['meshes'][0]['primitives'])]
    cv2.imwrite('/tmp/gk_prev.png',np.hstack([render_mesh(prims,30),render_mesh(prims,150),render_mesh(prims,90,70)]))
