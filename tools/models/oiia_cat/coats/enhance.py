import numpy as np, cv2
tex=cv2.imread('/tmp/oiia_cat_rigged_tex.png').astype(np.float32)/255
def ss(a,b,v):
    t=np.clip((v-a)/(b-a),0,1); return t*t*(3-2*t)
blur=cv2.GaussianBlur(tex,(0,0),2.0)
e=np.clip(tex+0.7*(tex-blur),0,1)               # crisper fur
L=(0.299*e[:,:,2]+0.587*e[:,:,1]+0.114*e[:,:,0])
def hx(h): return np.array([int(h[4:6],16),int(h[2:4],16),int(h[0:2],16)],np.float32)/255
def grad(stops,l):
    a,b,c=[hx(s) for s in stops]; l=np.clip(l,0,1)[...,None]
    return np.where(l<0.5,a+(b-a)*np.clip(l*2,0,1),b+(c-b)*np.clip(l*2-1,0,1))
Ln=np.clip((L-0.06)/(0.6),0,1)
Ln=Ln*Ln*(3-2*Ln)*0.35+Ln*0.65                   # a gentle S-curve: deeper stripes, brighter highlights
warm=grad(['1a120c','76604a','e6d5bd'],Ln)        # brown tabby tones
e=e*0.45+warm*0.55
# the eyes: dark pupils, green-gold irises, a catchlight
yy,xx=np.mgrid[0:1024,0:1024].astype(np.float32)
for (cx,cy,rx,ry) in [(176.7,495.0,11.5,12.5),(165.0,548.0,10.0,11.0)]:
    d=np.sqrt(((xx-cx)/rx)**2+((yy-cy)/ry)**2)
    inside=1-ss(0.88,1.0,d)
    ang=np.arctan2(yy-cy,xx-cx)
    fib=0.5+0.5*np.sin(ang*23.0)*np.sin(ang*7.0+1.3)                     # (the iris's fine radial streaks)
    iris=grad(['30331a','74703a','b89a52'],np.clip(0.25+L*0.9+0.18*fib-0.25*ss(0.75,0.95,d),0,1))
    iris=iris*0.75+e*0.25
    ring=ss(0.56,0.66,d)*inside
    pupil=np.dstack([np.full_like(L,0.03),np.full_like(L,0.03),np.full_like(L,0.04)])
    eye=pupil+(iris-pupil)*ring[...,None]
    hl=1-ss(0.05,0.16,np.sqrt(((xx-(cx-rx*0.3))/rx)**2+((yy-(cy-ry*0.35))/ry)**2))
    eye=eye+(1-eye)*hl[...,None]*0.75
    e=e+(eye-e)*inside[...,None]
cv2.imwrite('/tmp/tabby_plus.png',(np.clip(e,0,1)*255).astype(np.uint8))
c=(np.clip(e,0,1)*255).astype(np.uint8)[440:600,120:240]; o=cv2.imread('/tmp/oiia_cat_rigged_tex.png')[440:600,120:240]
cv2.imwrite('/tmp/eyecmp.png',cv2.resize(np.hstack([o,c]),(960,640),interpolation=cv2.INTER_CUBIC))
