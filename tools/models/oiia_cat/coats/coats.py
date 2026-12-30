import numpy as np, cv2
d=np.load('/tmp/catuv.npz'); W=d['W']; P=d['P']; ok=d['ok']
names=['body','hips','head','ear_l','ear_r','leg_fl','leg_fr','leg_bl','leg_br','paw_fl','paw_fr','paw_bl','paw_br','tail','tail_mid','tail_tip']
w={n:W[:,:,i] for i,n in enumerate(names)}
x,y,z=P[:,:,0],P[:,:,1],P[:,:,2]
def ss(a,b,v):
    t=np.clip((v-a)/(b-a),0,1); return t*t*(3-2*t)
head=w['head']; 
hm=ok&(head>0.5)
iz=np.argmax(np.where(hm,z,-99)); mz=np.unravel_index(iz,z.shape); muzzle=P[mz]; print('muzzle',muzzle)
dm=np.sqrt((x-muzzle[0])**2+((y-muzzle[1])*1.1)**2+((z-muzzle[2])*0.8)**2)
ears=w['ear_l']+w['ear_r']
tail=w['tail']*0.5+w['tail_mid']+w['tail_tip']
paws=w['paw_fl']+w['paw_fr']+w['paw_bl']+w['paw_br']
legs=(w['leg_fl']+w['leg_fr']+w['leg_bl']+w['leg_br'])
siam=np.maximum.reduce([np.clip(ears*1.2,0,1),np.clip(tail,0,1),np.clip(paws*1.2,0,1),np.clip(legs*(1-ss(4,10,y)),0,1)*0.9,
    head*(1-ss(6,11,dm)), (head+ears)*ss(29.5,32.5,y)])
siam=np.clip(siam,0,1)
# tuxedo white
chest=(w['body']+w['head']*0.3)*ss(9,15,z)*(1-ss(14,19,y))*(1-ss(4,8,np.abs(x-1)))
belly=(w['body']+w['hips'])*(1-ss(6,9,y))*(1-ss(5,9,np.abs(x-1)))
muz=head*(1-ss(3.5,6.5,dm))*(1-ss(muzzle[1]+0.5,muzzle[1]+3,y))
blaze=head*(1-ss(0.8,1.8,np.abs(x-muzzle[0])))*ss(muzzle[2]-9,muzzle[2]-3,z)*(1-ss(muzzle[1]+9,muzzle[1]+11,y))
pw=np.clip(paws*1.3,0,1)*(1-ss(3.5,6,y))
tux=np.clip(np.maximum.reduce([chest,belly,muz,blaze,pw]),0,1)
siam[~ok]=0; tux[~ok]=0
# grow into unused texels a little (seams)
def grow(m):
    m8=(m*255).astype(np.uint8)
    g=cv2.dilate(m8,np.ones((3,3),np.uint8),iterations=3)
    return np.where(ok,m8,g)
siam8=cv2.GaussianBlur(grow(siam),(5,5),0); tux8=cv2.GaussianBlur(grow(tux),(5,5),0)
prot=np.zeros((512,512),np.float32)
for (cx,cy,r) in [(88.5,247.5,9),(82.5,275,9),(62.5,256,6)]:
    yy,xx=np.mgrid[0:512,0:512]; dd=np.sqrt((xx-cx)**2+(yy-cy)**2); prot=np.maximum(prot,1-ss(r*0.7,r,dd))
prot8=(prot*255).astype(np.uint8)
mask=np.dstack([prot8,tux8,siam8])  # BGR: B=protect, G=tuxedo, R=siamese
cv2.imwrite('/home/claude/shadered_plus/src/main/resources/assets/skyblocks/textures/entity/oiia_cat_coat_masks.png',mask)
cv2.imwrite('/tmp/masks_dbg.png',np.hstack([cv2.cvtColor(siam8,cv2.COLOR_GRAY2BGR),cv2.cvtColor(tux8,cv2.COLOR_GRAY2BGR),cv2.cvtColor(prot8,cv2.COLOR_GRAY2BGR)]))
