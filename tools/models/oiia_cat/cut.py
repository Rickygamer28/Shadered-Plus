# Cuts the OIIA cat's mouth open - a slit along its mouth line, the lips parting, closed at the corners - and builds the
# inside of its mouth (palate, floor, throat, teeth, tongue). Writes /tmp/cat2/cut.npz (glTF space).
import bpy, bmesh, sys, math, numpy as np
from mathutils import Vector
SRC='/home/claude/shadered_plus/src/main/resources/assets/skyblocks/models/complex/oiia_cat.glb'
A=math.radians(-28.7)
FWD=Vector((math.sin(A),0,math.cos(A))); RIGHT=Vector((math.cos(A),0,-math.sin(A))); UP=Vector((0,1,0))
R0, RC = 10.25, 0.2       # (the face's middle, across)
FRONT_Y, FRONT_F, SLOPE, CORNER_F, HALF_W = 21.4, 24.3, 0.0, 20.8, 2.6
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.import_scene.gltf(filepath=SRC)
ob=[o for o in bpy.context.scene.objects if o.type=='MESH'][0]
bm=bmesh.new(); bm.from_mesh(ob.data)
for v in bm.verts: v.co=Vector((v.co.x, v.co.z, -v.co.y))
bm.normal_update()
uvl=bm.loops.layers.uv.active
F=lambda p: p.dot(FWD)
Rr=lambda p: p.dot(RIGHT)-R0-RC
n=(UP*math.cos(SLOPE)-FWD*math.sin(SLOPE)).normalized()
pt=Vector((0,FRONT_Y,0))+FWD*FRONT_F+RIGHT*(R0+RC)
side=lambda p: (p-pt).dot(n)
region=[f for f in bm.faces if all(F(v.co)>CORNER_F-2.5 and abs(Rr(v.co))<HALF_W+2.5 and abs(side(v.co))<3.0 for v in f.verts)]
geom=region+list({e for f in region for e in f.edges})+list({v for f in region for v in f.verts})
res=bmesh.ops.bisect_plane(bm, geom=geom, dist=1e-4, plane_co=pt, plane_no=n)
cut=[e for e in res['geom_cut'] if isinstance(e,bmesh.types.BMEdge)]
mid=lambda e: (e.verts[0].co+e.verts[1].co)/2
slit=[e for e in cut if F(mid(e))>CORNER_F and abs(Rr(mid(e)))<HALF_W]
bmesh.ops.split_edges(bm, edges=slit)
bm.normal_update()
bnd=[e for e in bm.edges if e.is_boundary and abs(side(mid(e)))<0.01 and F(mid(e))>CORNER_F-0.3]
below=lambda f: side(f.calc_center_median())<0
upE=[e for e in bnd if not below(e.link_faces[0])]; loE=[e for e in bnd if below(e.link_faces[0])]
lipLow={v for e in loE for v in e.verts if not any(not below(f) for f in v.link_faces)}
print('slit',len(slit),'lips',len(upE),len(loE),'lower lip verts',len(lipLow))
P=[];Nn=[];T=[];I=[];LOW=[];PART=[]
key={}
def add(co,no,uv,low,part,k=None):
    if k is not None and k in key: return key[k]
    i=len(P); P.append(tuple(co)); Nn.append(tuple(no)); T.append(tuple(uv)); LOW.append(low); PART.append(part)
    if k is not None: key[k]=i
    return i
for f in bm.faces:
    ids=[add(l.vert.co,l.vert.normal,(l[uvl].uv[0],1-l[uvl].uv[1]),1 if l.vert in lipLow else 0,0,(l.vert.index,round(l[uvl].uv[0],6),round(l[uvl].uv[1],6))) for l in f.loops]
    for k in range(1,len(ids)-1): I.append((ids[0],ids[k],ids[k+1]))
def chain(edges):
    vs=sorted({v for e in edges for v in e.verts}, key=lambda v: Rr(v.co))
    return [v.co.copy() for v in vs]
up=chain(upE); lo=chain(loE)
# ---- the inside of its mouth: in the texture's mouth patch (of 1024: palate 896-959 x 0-61, floor 960-1023 x 0-61,
# throat 896-959 x 62-127, teeth 960-991 x 62-95, lips 960-991 x 96-127, tongue 992-1023 x 62-127) ----
def UV(px,py): return (px/1024.0, py/1024.0)
def resample(pts,n):
    pts=[Vector(p) for p in pts]; d=[0]
    for i in range(1,len(pts)): d.append(d[-1]+(pts[i]-pts[i-1]).length)
    out=[]
    for k in range(n):
        s_=d[-1]*k/(n-1); i=max(1,min(len(pts)-1,next((j for j in range(1,len(pts)) if d[j]>=s_),len(pts)-1)))
        t=(s_-d[i-1])/max(1e-6,d[i]-d[i-1]); out.append(pts[i-1].lerp(pts[i],t))
    return out
NS=17
upR=resample(up,NS); loR=resample(lo,NS)
cU=sum(upR,Vector())/NS; cL=sum(loR,Vector())/NS
def sheet(rows, low, part, box, lip=None):
    """A grid through these rows of points (each NS long): its texture across box (u0,u1,v0,v1), row by row; the first
    `lip` of it the lips' dark lining."""
    ids=[]
    for r,row in enumerate(rows):
        f=r/(len(rows)-1); rid=[]
        for k,p in enumerate(row):
            u=box[0]+(box[1]-box[0])*k/(NS-1); v=box[2]+(box[3]-box[2])*f
            if lip is not None and r==0: uv=UV(966+20*k/(NS-1),100)
            elif lip is not None and r==1: uv=UV(966+20*k/(NS-1),124)
            else: uv=UV(u,v)
            lw=low[r] if isinstance(low,(list,tuple)) else low
            rid.append(add(p,(0,0,1),uv,lw,part))
        ids.append(rid)
    for r in range(len(rows)-1):
        for k in range(NS-1):
            a_,b_,c_,d_=ids[r][k],ids[r][k+1],ids[r+1][k],ids[r+1][k+1]
            I.append((a_,c_,d_)); I.append((a_,d_,b_))
    return ids
def inward(row, c, depth, dy, shrink, arch):
    out=[]
    for k,p in enumerate(row):
        sx=k/(NS-1)*2-1; edge=sx*sx                   # (0 middle, 1 at the corners)
        q=c+(p-c)*shrink
        out.append(Vector((q.x,p.y,q.z))-FWD*(depth*(1-0.6*edge))+UP*(dy+arch*(1-edge)))
    return out
# the palate: from just inside the upper lip, arching up and back (rows: lip, its dark lining, then three deeper)
pal=[upR, inward(upR,cU,0.18,0.06,0.97,0.0), inward(upR,cU,0.9,0.28,0.9,0.18), inward(upR,cU,1.8,0.42,0.84,0.3), inward(upR,cU,2.6,0.4,0.78,0.3)]
flo=[loR, inward(loR,cL,0.18,-0.06,0.97,0.0), inward(loR,cL,0.9,-0.22,0.9,-0.1), inward(loR,cL,1.8,-0.3,0.84,-0.16), inward(loR,cL,2.6,-0.26,0.78,-0.12)]
P_ids=sheet(pal,0,1,(898,958,4,58),lip=True)
F_ids=sheet(flo,1,2,(962,1022,4,58),lip=True)
# the throat at its back: from the palate's back edge down to the floor's, bowing back in its middle
thr=[pal[-1]]
for f in (0.33,0.66):
    row=[]
    for k in range(NS):
        sx=k/(NS-1)*2-1
        row.append(pal[-1][k].lerp(flo[-1][k],f)-FWD*0.35*(1-sx*sx))
    thr.append(row)
thr.append(flo[-1])
sheet(thr,[0,0,1,1],3,(898,958,66,124))
# its cheeks: closing each side, from the palate's edge down to the floor's (so nothing's seen through)
for side in (0,NS-1):
    for r in range(1,len(pal)-1):
        a0=add(pal[r][side],(0,0,1),UV(910,90),0,3); a1=add(pal[r+1][side],(0,0,1),UV(910,100),0,3)
        b0=add(flo[r][side],(0,0,1),UV(910,110),1,3); b1=add(flo[r+1][side],(0,0,1),UV(910,120),1,3)
        I.extend([(a0,b0,b1),(a0,b1,a1)])
# teeth: two fangs a jaw (little cones), and a row of tiny incisors at the front
def cone(base, dirv, length, radius, low, part):
    tip=base+dirv*length
    ax=dirv.normalized(); s1=ax.cross(RIGHT).normalized(); s2=ax.cross(s1).normalized()
    ring=[add(base+(s1*math.cos(t)+s2*math.sin(t))*radius,(0,0,1),UV(964+20*j/6,70),low,part) for j,t in enumerate([j*2*math.pi/6 for j in range(6)])]
    it=add(tip,(0,0,1),UV(976,93),low,part)
    for j in range(6): I.append((ring[j],ring[(j+1)%6],it))
for sgn in (-1,1):
    k=int(round((NS-1)*(0.5+0.3*sgn)))
    cone(pal[1][k]-FWD*0.32+UP*0.06,(-UP+FWD*0.06).normalized(),0.42,0.12,0,4)
    cone(flo[1][k]-FWD*0.38-UP*0.05,(UP+FWD*0.04).normalized(),0.26,0.09,1,5)
for j in range(5):
    k=int(round((NS-1)*(0.38+0.06*j)))
    cone(pal[1][k]-FWD*0.22+UP*0.04,-UP,0.09,0.05,0,4)
    cone(flo[1][k]-FWD*0.26-UP*0.04,UP,0.07,0.045,1,5)
# the tongue: rounded, thick (its top and its underside), lying on the floor - its own bone, for lapping
base=flo[3][NS//2]+UP*0.1; tipp=flo[1][NS//2]-FWD*0.05+UP*0.1
NT,NA=9,7
def tongue_rows(top):
    rows=[]
    for i in range(NT):
        t=i/(NT-1); c=base.lerp(tipp,t)
        half=0.92*(0.8+0.2*math.sin(math.pi*min(1,t*1.3)))*(1-0.6*t**3)
        row=[]
        for j in range(NA):
            a=j/(NA-1)*2-1
            hgt=(0.2*(1-a*a)-0.05*math.exp(-(a/0.25)**2)) if top else -0.08*(1-a*a)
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
         low=np.array(LOW,np.uint8),part=np.array(PART,np.uint8),
         frame=np.array([list(FWD),list(RIGHT),list(UP),list(pt),list(n)],np.float32),
         params=np.array([R0+RC,FRONT_Y,FRONT_F,CORNER_F,HALF_W],np.float32),tongue=np.array([list(base),list(tipp)],np.float32))
print('verts',len(P),'tris',len(I))
