import numpy as np, cv2
tex=cv2.imread('/tmp/tabby_plus.png').astype(np.float32)/255  # BGR 1024
m=cv2.imread('/home/claude/shadered_plus/src/main/resources/assets/skyblocks/textures/entity/oiia_cat_coat_masks.png').astype(np.float32)/255
m=cv2.resize(m,(1024,1024),interpolation=cv2.INTER_LINEAR)
prot,tux,siam=m[:,:,0],m[:,:,1],m[:,:,2]
L=(0.299*tex[:,:,2]+0.587*tex[:,:,1]+0.114*tex[:,:,0])
def hx(h): return np.array([int(h[4:6],16),int(h[2:4],16),int(h[0:2],16)],np.float32)/255  # to BGR
def grad(stops,l):
    a,b,c=[hx(s) for s in stops]
    l=np.clip(l,0,1)[...,None]
    lo=a+(b-a)*np.clip(l*2,0,1); hi=b+(c-b)*np.clip(l*2-1,0,1)
    return np.where(l<0.5,lo,hi)
LO,HI=0.08,0.62
Ln=np.clip((L-LO)/(HI-LO),0,1)
COATS={
 'ginger':['3f1a08','b35c22','f0c08f'],'grey':['24272d','6b7480','cfd5dc'],'black':['0c0c0f','26262b','57565c'],
 'white':['9a948e','e2ddd6','ffffff'],'cream':['7a5a3e','d8b48a','f9ebd3'],'chocolate':['22140d','5e3b28','a9856c']}
def make(name):
    if name=='siamese':
        body=grad(['b9a58c','eadfcf','fbf6ee'],Ln); pts=grad(['2a1a12','4e3426','7d5d48'],Ln)
        c=body+(pts-body)*siam[...,None]
    elif name=='tuxedo':
        blk=grad(COATS['black'],Ln); wht=grad(['b8b2ac','ecebe8','ffffff'],Ln)
        c=blk+(wht-blk)*tux[...,None]
    else: c=grad(COATS[name],Ln)
    c=c+(tex-c)*prot[...,None]
    return (np.clip(c,0,1)*255).astype(np.uint8)
names=['ginger','grey','black','white','cream','chocolate','siamese','tuxedo']
out={n:make(n) for n in names}
np.savez('/tmp/coats.npz',**out)
