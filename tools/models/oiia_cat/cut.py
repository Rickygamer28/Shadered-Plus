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
# ---- the inside of its mouth: in the texture's mouth patch (pixels 896-1023 x 0-127 of 1024) ----
def UV(px,py): return (px/1024.0, py/1024.0)
def strip(a,b,low,part,u0,u1,v0,v1,nrm,lowb=None):
    # a quad strip between two point rows (same length): a's row at v0, b's at v1, across from u0 to u1
    ia=[];ib=[]
    for k,(p,q) in enumerate(zip(a,b)):
        u=u0+(u1-u0)*k/max(1,len(a)-1)
        ia.append(add(p,nrm,UV(u,v0),low,part)); ib.append(add(q,nrm,UV(u,v1),low if lowb is None else lowb,part))
    for k in range(len(a)-1):
        I.append((ia[k],ib[k],ib[k+1])); I.append((ia[k],ib[k+1],ia[k+1]))
    return ia,ib
def resample(pts,n):
    pts=[Vector(p) for p in pts]; d=[0]
    for i in range(1,len(pts)): d.append(d[-1]+(pts[i]-pts[i-1]).length)
    out=[]
    for k in range(n):
        s=d[-1]*k/(n-1); i=max(1,min(len(pts)-1,next((j for j in range(1,len(pts)) if d[j]>=s),len(pts)-1)))
        t=(s-d[i-1])/max(1e-6,d[i]-d[i-1]); out.append(pts[i-1].lerp(pts[i],t))
    return out
NS=13
upR=resample(up,NS); loR=resample(lo,NS)
def inward(row,depth,dy,shrink):
    c=sum(row,Vector())/len(row)
    out=[]
    for k,p in enumerate(row):
        s=abs(k/(len(row)-1)*2-1)             # (0 in the middle, 1 at the corners)
        q=c+(p-c)*shrink
        q=Vector((q.x,p.y,q.z))-FWD*(depth*(1-0.55*s*s))+UP*dy
        out.append(q)
    return out
# (lips' inner faces, a little inside the lips: the same points, kept: the strip starts on the lip line)
palateIn=inward(upR,2.6,0.35,0.78); floorIn=inward(loR,2.6,-0.2,0.78)
strip(upR,palateIn,0,1,898,958,4,58,(0,-1,0))       # palate: pink, ridged (head)
strip(loR,floorIn,1,2,962,1022,4,58,(0,1,0))         # floor of its mouth (jaw)
strip(palateIn,floorIn,0,3,898,958,66,124,(0,0,1),lowb=1)  # throat: dark (stretching between)
# teeth: little fangs - two hanging from its upper lip, two up from its lower, near the corners
def fang(base,dirv,length,width,low,part):
    a=base+RIGHT*width; b=base-RIGHT*width; tip=base+dirv*length - FWD*0.15
    back=base-FWD*0.25
    ia=add(a,FWD,UV(962,66),low,part); ib=add(b,FWD,UV(990,66),low,part); it=add(tip,FWD,UV(976,94),low,part); ik=add(back,FWD,UV(976,66),low,part)
    I.extend([(ia,ib,it),(ib,ik,it),(ik,ia,it)])
for s in (-1,1):
    k=int(round((NS-1)*(0.5+0.28*s)))
    fang(upR[k]-FWD*0.45,-UP,0.5,0.15,0,4)
    fang(loR[k]-FWD*0.5,UP,0.32,0.12,1,5)
# the tongue: on the floor of its mouth, a flat rounded tongue (its own bone, for lapping)
fc=sum(floorIn,Vector())/len(floorIn); lc=sum(loR,Vector())/len(loR)
base=fc+(lc-fc)*0.15+UP*0.15; tipp=lc-FWD*0.25+UP*0.12
NT,NA=7,5
rows=[]
for i in range(NT):
    t=i/(NT-1); c=base.lerp(tipp,t)
    half=0.95*(0.75+0.25*math.sin(math.pi*min(1,t*1.4)))*(1-0.55*t*t)
    row=[]
    for j in range(NA):
        a=j/(NA-1)*2-1
        row.append(c+RIGHT*(a*half)+UP*(0.18*(1-a*a)-0.06*abs(a)))
    rows.append(row)
tid=[[add(rows[i][j],(0,1,0),UV(994+26*j/(NA-1),66+56*i/(NT-1)),2,6) for j in range(NA)] for i in range(NT)]
for i in range(NT-1):
    for j in range(NA-1):
        I.append((tid[i][j],tid[i+1][j],tid[i+1][j+1])); I.append((tid[i][j],tid[i+1][j+1],tid[i][j+1]))
np.savez('/tmp/cat2/cut.npz',P=np.array(P,np.float32),N=np.array(Nn,np.float32),T=np.array(T,np.float32),I=np.array(I,np.uint32),
         low=np.array(LOW,np.uint8),part=np.array(PART,np.uint8),
         frame=np.array([list(FWD),list(RIGHT),list(UP),list(pt),list(n)],np.float32),
         params=np.array([R0+RC,FRONT_Y,FRONT_F,CORNER_F,HALF_W],np.float32),tongue=np.array([list(base),list(tipp)],np.float32))
print('verts',len(P),'tris',len(I))
