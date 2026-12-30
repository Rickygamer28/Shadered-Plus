import numpy as np, cv2, sys
def render(P,T,I,tex,yaw,pitch,center,scale,S=700,wire=False,cols=None):
    th=np.radians(yaw); c,s=np.cos(th),np.sin(th)
    Q=P-center
    X=Q[:,0]*c-Q[:,2]*s; Z=Q[:,0]*s+Q[:,2]*c; Y=Q[:,1]
    ph=np.radians(pitch); Y2=Y*np.cos(ph)+Z*np.sin(ph); Z2=-Y*np.sin(ph)+Z*np.cos(ph)
    px=X*scale+S/2; py=S/2-Y2*scale
    img=np.full((S,S,3),60,np.uint8); zb=np.full((S,S),-1e9)
    H,W=tex.shape[:2]
    order=np.argsort(Z2[I].mean(1))
    pts=np.stack([px,py],1)
    # painter's with per-triangle texture sampling via cv2 warp is heavy; use flat color sampled at centroid uv for speed when big
    for t in I[order]:
        tri=pts[t].astype(np.float32)
        if (tri[:,0].max()<0) or (tri[:,0].min()>S) or (tri[:,1].max()<0) or (tri[:,1].min()>S): continue
        src=(T[t]*[W,H]).astype(np.float32)
        x0,y0=np.floor(tri.min(0)).astype(int); x1,y1=np.ceil(tri.max(0)).astype(int)
        x0=max(x0,0);y0=max(y0,0);x1=min(x1,S-1);y1=min(y1,S-1)
        if x1<=x0 or y1<=y0: continue
        M=cv2.getAffineTransform(tri-np.float32([x0,y0]),src)
        patch=cv2.warpAffine(tex,M,(x1-x0+1,y1-y0+1),flags=cv2.WARP_INVERSE_MAP|cv2.INTER_LINEAR,borderMode=cv2.BORDER_REPLICATE)
        mask=np.zeros((y1-y0+1,x1-x0+1),np.uint8); cv2.fillConvexPoly(mask,(tri-[x0,y0]).astype(np.int32),1)
        reg=img[y0:y1+1,x0:x1+1]; reg[mask>0]=patch[mask>0] if cols is None else cols[t].mean(0)
    if wire:
        for t in I[order]:
            if Z2[t].mean()> -1e9: cv2.polylines(img,[pts[t].astype(np.int32)],True,(0,200,255),1)
    return img
