import numpy as np, cv2, sys
sys.path.insert(0,'/tmp')
base=cv2.imread('/tmp/gecko_in/gecko_body.png').astype(np.float32)/255
m=cv2.imread('/tmp/gecko_in/gecko_masks.png',cv2.IMREAD_UNCHANGED).astype(np.float32)/255
m=cv2.resize(m,(base.shape[1],base.shape[0]))
bands,stripe,spots,dors=m[...,0],m[...,1],m[...,2],m[...,3]   # BGRA
L=0.299*base[...,2]+0.587*base[...,1]+0.114*base[...,0]
def hx(h): return np.array([int(h[4:6],16),int(h[2:4],16),int(h[0:2],16)],np.float32)/255
def grad(st,l):
    a,b,c=[hx(s) for s in st]; l=np.clip(l,0,1)[...,None]
    return np.where(l<0.5,a+(b-a)*np.clip(l*2,0,1),b+(c-b)*np.clip(l*2-1,0,1))
Ln=np.clip((L-0.15)/0.6,0,1)
def mixm(a,b,k): return a+(b-a)*np.clip(k,0,1)[...,None]
SK={
 'leopard': dict(back=['8a5a12','e0a530','f8e08a'],belly=['b8a890','f0e8d8','fffaf0'],spot='241e1a',stripe=None,band='3a2e26'),
 'crested': dict(back=['5a3418','b8742e','e8b678'],belly=['a08060','e0c8a0','f8ecd0'],spot='3a2414',stripe='f2e2be',band=None),
 'tokay':   dict(back=['2e3a58','6878a0','b0bcd8'],belly=['8a909a','cfd4dc','f2f4f8'],spot='e8642a',stripe=None,band='e8642a'),
 'albino':  dict(back=['c89a7a','f0d0b0','fff4e8'],belly=['d8c8c0','f6ece6','ffffff'],spot='c88a6a',stripe=None,band='d8a080'),
}
def make(n):
    s=SK[n]; back=grad(s['back'],Ln); belly=grad(s['belly'],Ln)
    c=mixm(belly,back,dors)
    detail=(L-cv2.GaussianBlur(L,(0,0),3))[...,None]   # its scales, kept
    if s['spot']: c=mixm(c,hx(s['spot'])*(0.75+0.5*Ln[...,None]),spots*0.95)
    if s['stripe']: c=mixm(c,grad(['b8a080',s['stripe'],'ffffff'],Ln),stripe*0.9)
    if s['band']: c=mixm(c,hx(s['band'])*(0.7+0.6*Ln[...,None]),bands*0.85)
    c=np.clip(c+detail*0.9,0,1)
    return (c*255).astype(np.uint8)
from gk_render import render_mesh
from gk_parse import load
j,acc=load('/tmp/gecko_in/gecko.glb')
eye=cv2.imread('/tmp/gecko_in/gecko_eye.png')
rows=[]
for n in ['house']+list(SK):
    t=(base*255).astype(np.uint8) if n=='house' else make(n)
    if n!='house': cv2.imwrite(f'/tmp/gecko_in/skin_{n}.png',t)
    prims=[(acc(p['attributes']['POSITION']),acc(p['attributes']['TEXCOORD_0']),acc(p['indices']).ravel(),[t,eye][i]) for i,p in enumerate(j['meshes'][0]['primitives'])]
    rows.append(np.hstack([render_mesh(prims,30,S=300),render_mesh(prims,90,70,S=300)]))
cv2.imwrite('/tmp/gk_skins.png',np.vstack([np.hstack(rows[:3]+[]) if False else np.hstack(rows[0:2]),np.hstack(rows[2:4]),np.hstack([rows[4],np.zeros_like(rows[4])])]))
