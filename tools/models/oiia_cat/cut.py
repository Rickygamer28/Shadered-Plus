# Opens the OIIA cat's mouth - the model has its own thin mouth slot, along its painted mouth line: its upper lip the
# slot's front edge, its lower lip the back one, meeting at the corners - and builds the inside of its mouth (one bag
# from lip to lip: palate, throat, floor; teeth, tongue). Writes /tmp/cat2/cut.npz (glTF space).
import bpy, bmesh, sys, math, numpy as np
from mathutils import Vector
SRC='/home/claude/shadered_plus/src/main/resources/assets/skyblocks/models/complex/oiia_cat.glb'
A=math.radians(-28.7)
FWD=Vector((math.sin(A),0,math.cos(A))); RIGHT=Vector((math.cos(A),0,-math.sin(A))); UP=Vector((0,1,0))
R0, RC = 10.25, 0.2       # (the face's middle, across)
FRONT_Y, FRONT_F, CORNER_F, HALF_W = 22.0, 25.0, 23.0, 2.0
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=SRC)
ob=[o for o in bpy.context.scene.objects if o.type=='MESH'][0]
bm=bmesh.new(); bm.from_mesh(ob.data)
for v in bm.verts: v.co=Vector((v.co.x, v.co.z, -v.co.y))
bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-5)   # (its glTF split at texture seams: whole again)
bm.normal_update()
uvl=bm.loops.layers.uv.active
F=lambda p: p.dot(FWD)
Rr=lambda p: p.dot(RIGHT)-R0-RC
# its mouth slot: the loop of open edges at the front of its muzzle, split at its two corners
mo=[e for e in bm.edges if e.is_boundary and all(F(v.co)>21 and abs(Rr(v.co))<3.5 and 20<v.co.y<23.5 for v in e.verts)]
nb={}
for e in mo:
    a_,b_=e.verts; nb.setdefault(a_,[]).append(b_); nb.setdefault(b_,[]).append(a_)
assert all(len(x)==2 for x in nb.values()), 'the mouth slot is not one loop'
loop=[next(iter(nb))]; prev=None
while True:
    nx=[w for w in nb[loop[-1]] if w is not prev]
    if nx[0] is loop[0]: break
    prev=loop[-1]; loop.append(nx[0])
assert len(loop)==len(nb)
cl=min(range(len(loop)),key=lambda i: Rr(loop[i].co)); loop=loop[cl:]+loop[:cl]
cr=max(range(len(loop)),key=lambda i: Rr(loop[i].co))
c1=loop[:cr+1]; c2=loop[cr:]+loop[:1]; c2=c2[::-1]           # (both corner to corner, left to right)
mf=lambda c: sum(F(v.co) for v in c)/len(c)
upV,loV=(c1,c2) if mf(c1)>mf(c2) else (c2,c1)
lipUp=set(upV[1:-1]); lipLow=set(loV[1:-1])                # (the corners themselves stay put)
print('slot',len(mo),'upper',len(upV),'lower',len(loV))
P=[];Nn=[];T=[];I=[];LOW=[];PART=[];JW=[]
key={}
def add(co,no,uv,low,part,k=None,jw=None):
    if k is not None and k in key: return key[k]
    i=len(P); P.append(tuple(co)); Nn.append(tuple(no)); T.append(tuple(uv)); LOW.append(low); PART.append(part)
    JW.append(float(low==1) if jw is None else jw)
    if k is not None: key[k]=i
    return i
for f in bm.faces:
    ids=[add(l.vert.co,l.vert.normal,(l[uvl].uv[0],1-l[uvl].uv[1]),1 if l.vert in lipLow else (3 if l.vert in lipUp else 0),0,(l.vert.index,round(l[uvl].uv[0],6),round(l[uvl].uv[1],6))) for l in f.loops]
    for k in range(1,len(ids)-1): I.append((ids[0],ids[k],ids[k+1]))
up=[v.co.copy() for v in upV]; lo=[v.co.copy() for v in loV]
# ---- the inside of its mouth: in the texture's mouth patch (of 1024: palate 896-959 x 0-61, floor 960-1023 x 0-61,
# throat 896-959 x 62-127, teeth 960-991 x 62-95, lips 960-991 x 96-127, tongue 992-1023 x 62-127) ----
def UV(px,py): return (px/1024.0, py/1024.0)
def arcs(pts):
    d=[0.0]
    for i in range(1,len(pts)): d.append(d[-1]+(pts[i]-pts[i-1]).length)
    return [x/d[-1] for x in d]
def at(pts,ts,t):
    i=max(1,min(len(pts)-1,next((j for j in range(1,len(pts)) if ts[j]>=t),len(pts)-1)))
    u=(t-ts[i-1])/max(1e-9,ts[i]-ts[i-1]); return pts[i-1].lerp(pts[i],u)
tu,tl=arcs(up),arcs(lo)
cols=sorted(set([round(t,4) for t in tu+tl+[k/40 for k in range(41)]]))
cols=[t for i,t in enumerate(cols) if i==0 or t-cols[i-1]>0.004]
NS=len(cols)
kt=lambda t: min(range(NS),key=lambda k: abs(cols[k]-t))
upR=[at(up,tu,t) for t in cols]; loR=[at(lo,tl,t) for t in cols]
cU=sum(upR,Vector())/NS; cL=sum(loR,Vector())/NS
# the inside of its mouth: one bag from its upper lip round to its lower lip - its palate arching up, back to its
# throat, its floor dipping down and forward again - every column of it pinched flat at the corners (so they close),
# stretching as its jaw drops (its jaw's share of each row easing over its throat; the floor all the jaw's)
D, A_UP, A_DN = 2.2, 0.8, 0.12
CB=(cU+cL)/2-FWD*(D+1.5)
def bagpt(k, th):
    sx=cols[k]*2-1; tau=max(0.0,1-sx*sx)
    base=upR[k]*((1+math.cos(th))/2)+loR[k]*((1-math.cos(th))/2)
    mid_=(upR[k]+loR[k])/2; inn=CB-mid_; inn.y=0; inn.normalize()   # (in towards the back of its mouth, not out its cheeks)
    s2=math.sin(2*th)
    return base+inn*(D*tau*math.sin(th))+UP*(tau*(A_UP if s2>0 else A_DN)*s2)
def jshare(th):
    t=min(1.0,max(0.0,(th/math.pi-0.3)/0.32)); return t*t*(3-2*t)
def half(ths, part, box):
    ids=[]
    for r,th in enumerate(ths):
        f=r/(len(ths)-1)
        ids.append([add(bagpt(k,th),(0,0,1),UV(box[0]+(box[1]-box[0])*cols[k],box[2]+(box[3]-box[2])*f),
                        1 if th>math.pi/2 else 0,part,jw=jshare(th)) for k in range(NS)])
    for r in range(len(ths)-1):
        for k in range(NS-1):
            a_,b_,c_,d_=ids[r][k],ids[r][k+1],ids[r+1][k],ids[r+1][k+1]
            I.append((a_,c_,d_)); I.append((a_,d_,b_))
    return ids
PI=math.pi
TH_P=[0,0.05*PI,0.13*PI,0.24*PI,0.37*PI,0.5*PI]            # (its lip, its dark lining, then in)
half(TH_P,1,(898,958,4,58))
half([PI-t for t in TH_P],2,(962,1022,4,58))
# teeth: two fangs a jaw (little cones), and a row of tiny incisors at the front
def cone(base, dirv, length, radius, low, part):
    tip=base+dirv*length
    ax=dirv.normalized(); s1=ax.cross(RIGHT).normalized(); s2=ax.cross(s1).normalized()
    ring=[add(base+(s1*math.cos(t)+s2*math.sin(t))*radius,(0,0,1),UV(964+20*j/6,70),low,part) for j,t in enumerate([j*2*math.pi/6 for j in range(6)])]
    it=add(tip,(0,0,1),UV(976,93),low,part)
    for j in range(6): I.append((ring[j],ring[(j+1)%6],it))
for sgn in (-1,1):
    k=kt(0.5+0.2*sgn)
    cone(bagpt(k,0.1*PI),(-UP+FWD*0.06).normalized(),0.36,0.11,0,4)
    cone(bagpt(k,0.9*PI),(UP+FWD*0.04).normalized(),0.22,0.08,1,5)
for j in range(4):
    k=kt(0.41+0.06*j)
    cone(bagpt(k,0.05*PI),-UP,0.08,0.045,0,4)
# the tongue: rounded, thick (its top and its underside), lying on the floor - its own bone, for lapping
base=bagpt(kt(0.5),0.62*PI)+UP*0.07; tipp=bagpt(kt(0.5),0.9*PI)+UP*0.07
NT,NA=13,9
def tongue_rows(top):
    rows=[]
    for i in range(NT):
        t=i/(NT-1); c=base.lerp(tipp,t)
        half=0.74*(0.8+0.2*math.sin(math.pi*min(1,t*1.3)))*(1-0.6*t**3)
        row=[]
        for j in range(NA):
            a=j/(NA-1)*2-1
            hgt=(0.11*(1-a*a)-0.015*math.exp(-(a/0.3)**2)) if top else -0.06*(1-a*a)
            row.append(c+RIGHT*(a*half)+UP*(hgt*(1-0.5*t**4)))
        rows.append(row)
    return rows
for top in (True,False):
    rows=tongue_rows(top)
    tid=[[add(rows[i][j],(0,1 if top else -1,0),UV(994+26*j/(NA-1),66+56*i/(NT-1)),2,6) for j in range(NA)] for i in range(NT)]
    for i in range(NT-1):
        for j in range(NA-1):
            if top: I.extend([(tid[i][j],tid[i+1][j],tid[i+1][j+1]),(tid[i][j],tid[i+1][j+1],tid[i][j+1])])
            else: I.extend([(tid[i][j],tid[i+1][j+1],tid[i+1][j]),(tid[i][j],tid[i][j+1],tid[i+1][j+1])])
np.savez('/tmp/cat2/cut.npz',P=np.array(P,np.float32),N=np.array(Nn,np.float32),T=np.array(T,np.float32),I=np.array(I,np.uint32),
         low=np.array(LOW,np.uint8),part=np.array(PART,np.uint8),jw=np.array(JW,np.float32),
         frame=np.array([list(FWD),list(RIGHT),list(UP),[0,FRONT_Y,0],[0,1,0]],np.float32),
         params=np.array([R0+RC,FRONT_Y,FRONT_F,CORNER_F,HALF_W],np.float32),tongue=np.array([list(base),list(tipp)],np.float32),
         lipu=np.array([list(p) for p in up],np.float32),lipl=np.array([list(p) for p in lo],np.float32))
print('verts',len(P),'tris',len(I))
