import numpy as np, cv2
d=np.load('/tmp/gk_uv.npz'); P=d['P']; N=d['N']; ok=d['ok']; tail=d['tail']; legs=d['legs']; head=d['head']
def ss(a,b,v):
    t=np.clip((v-a)/(b-a),0,1); return t*t*(3-2*t)
x,y,z=P[...,0]*1000,P[...,1]*1000,P[...,2]*1000  # mm
ny=N[...,1]/np.maximum(1e-6,np.linalg.norm(N,axis=2))
dors=ss(-0.25,0.45,ny)
# spots: jittered grid of blobs in 3D (mm)
rng=np.random.default_rng(5)
cell=2.1
spots=np.zeros(x.shape)
gx=np.floor(x/cell); gy=np.floor(y/cell); gz=np.floor(z/cell)
for dx in (-1,0,1):
  for dy in (-1,0,1):
    for dz in (-1,0,1):
        cx,cy,cz=gx+dx,gy+dy,gz+dz
        h=(cx*73856093+cy*19349663+cz*83492791).astype(np.int64)
        r1=((h*1103515245+12345)%65536)/65536; r2=((h*22695477+1)%65536)/65536; r3=((h*134775813+7)%65536)/65536; r4=((h*69069+3)%65536)/65536
        px=(cx+r1)*cell; py=(cy+r2)*cell; pz=(cz+r3)*cell
        rad=0.45+0.55*r4
        dd=np.sqrt((x-px)**2+(y-py)**2+(z-pz)**2)
        spots=np.maximum(spots,1-ss(rad*0.6,rad,dd))
spots*=ss(0.0,0.35,dors+0.2*legs)
# crested: a pale stripe down its back, and pale "pinstripes" along its sides
stripe=(1-ss(1.6,2.6,np.abs(x)))*ss(0.55,0.8,dors)*(1-tail)*(1-head*0.6)
pin=(1-ss(0.25,0.6,np.abs(np.abs(x)-4.2)))*ss(0.3,0.6,dors)*(1-tail)*(1-legs)
stripe=np.maximum(stripe,pin*0.8)
# tail bands
bands=(0.5+0.5*np.sin(z*0.85))**3*tail*ss(0.0,0.4,dors+0.3)
m=np.dstack([bands,stripe,spots,dors])  # BGRA -> R=dors,G=spots,B=stripe,A=bands
m[~ok]=0
m8=(np.clip(m,0,1)*255).astype(np.uint8)
grow=cv2.dilate(m8,np.ones((3,3),np.uint8),iterations=4)
m8=np.where(ok[...,None],m8,grow)
m8=cv2.GaussianBlur(m8,(3,3),0)
cv2.imwrite('/tmp/gecko_in/gecko_masks.png',m8)
cv2.imwrite('/tmp/gk_masks_dbg.png',np.hstack([m8[...,3],m8[...,2],m8[...,1],m8[...,0]]))
