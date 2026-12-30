import sys; sys.path.insert(0,'/tmp')
import numpy as np, cv2, math
from gk_parse import load
from gk_render import render_mesh
j,acc=load('/tmp/gecko_in/gecko.glb')
sk=j['skins'][0]; names=[j['nodes'][k]['name'] for k in sk['joints']]; idx_of={n:i for i,n in enumerate(names)}
node2b={k:i for i,k in enumerate(sk['joints'])}
parent=[-1]*len(names)
for ni,nd in enumerate(j['nodes']):
    if ni in node2b:
        for c in nd.get('children',[]):
            if c in node2b: parent[node2b[c]]=node2b[ni]
ibm=acc(sk['inverseBindMatrices']).reshape(-1,4,4)
joint=[np.linalg.inv(M.T)[:3,3] for M in ibm]
def R(axis,deg):
    a=math.radians(deg); c,s=math.cos(a),math.sin(a); M=np.eye(4)
    if axis=='y': M[0,0]=c;M[0,2]=s;M[2,0]=-s;M[2,2]=c
    if axis=='x': M[1,1]=c;M[1,2]=-s;M[2,1]=s;M[2,2]=c
    if axis=='z': M[0,0]=c;M[0,1]=-s;M[1,0]=s;M[1,1]=c
    return M
def T(v): M=np.eye(4); M[:3,3]=v; return M
def pose(cycle,move,time=0,look=0,crouch=0,sleep=0,lunge=0,seed=0):
    L=[np.eye(4) for _ in names]
    def turn(b,yaw,pitch,roll):
        if b not in idx_of: return
        i=idx_of[b]; at=joint[i]; L[i]=T(at)@R('y',yaw)@R('x',pitch)@R('z',roll)@T(-at)
    tau=2*math.pi; ph=cycle*tau; mv=move; sl=sleep
    bend=11*mv*math.sin(ph)
    turn('spine.004',bend-16*sl,0,0); turn('spine.003',-bend*0.7-10*sl,0,0); turn('spine.002',-bend*0.7-10*sl,0,0); turn('spine.001',-bend*0.3-8*sl,0,0)
    turn('head.001',bend*0.5+look-22*sl,6*sl-8*lunge+2*crouch,0); turn('head.002',0,3*lunge,0)
    TAIL=['tail.%03d'%k for k in range(1,10)]
    sway=math.sin(time*0.9+seed*5)*4*(1-mv)*(1-sl)
    for k,tb in enumerate(TAIL):
        wave=9*mv*math.sin(ph-0.6*(k+1))*(0.6+0.08*k)+sway*(0.4+0.1*k)
        curl=sl*(14 if k<2 else 26)
        turn(tb,(bend if k==0 else 0)+wave+curl,-3*crouch if k==0 else 0,0)
    LEGS=[['leg.humerus.L','leg.radius.L','foot.front.L'],['leg.humerus.R','leg.radius.R','foot.front.R'],['leg.femur.L','leg.tibia.L.','foot.hind.L'],['leg.femur.R','leg.tibia.R','foot.hind.R']]
    PH=[0,0.5,0.5,0]
    for i in range(4):
        left=i%2==0; front=i<2; p=(cycle+PH[i])*tau
        swing=math.cos(p)*26*mv; lift=max(0,math.sin(p))*28*mv; tuck=sl*(-30 if front else 30)+crouch*(6 if front else -6); side=1 if left else -1
        turn(LEGS[i][0],-side*(swing+tuck),0,side*(lift-8*crouch)); turn(LEGS[i][1],0,0,-side*lift*0.7); turn(LEGS[i][2],0,0,-side*lift*0.3)
    G=[None]*len(names)
    def glob(i):
        if G[i] is not None: return G[i]
        G[i]=L[i] if parent[i]<0 else glob(parent[i])@L[i]; return G[i]
    return [glob(i) for i in range(len(names))]
def skin(prim,G):
    pos=acc(prim['attributes']['POSITION']); jo=acc(prim['attributes']['JOINTS_0']); we=acc(prim['attributes']['WEIGHTS_0'])
    P=np.c_[pos,np.ones(len(pos))]; out=np.zeros((len(pos),3))
    for k in range(4):
        Ms=np.array([G[b] for b in jo[:,k]])
        out+=we[:,k:k+1]*np.einsum('nij,nj->ni',Ms,P)[:,:3]
    return out
tex=[cv2.imread(sys.argv[1] if len(sys.argv)>1 else '/tmp/gecko_in/gecko_body.png'),cv2.imread('/tmp/gecko_in/gecko_eye.png')]
prims=j['meshes'][0]['primitives']
def view(G,yaw=90,pitch=70,S=280):
    pr=[(skin(p,G),acc(p['attributes']['TEXCOORD_0']),acc(p['indices']).ravel(),tex[i]) for i,p in enumerate(prims)]
    return render_mesh(pr,yaw,pitch,S=S)
frames=[view(pose(c,1.0)) for c in (0,0.25,0.5,0.75)]
side=[view(pose(c,1.0),0,5) for c in (0,0.25)]
rest=[view(pose(0,0,sleep=1.0)),view(pose(0,0,crouch=1,look=30)),view(pose(0,0,lunge=1),0,5)]
cv2.imwrite('/tmp/gk_anim.png',np.vstack([np.hstack(frames),np.hstack(side+[rest[2],np.zeros_like(rest[2])]),np.hstack(rest[:2]+[np.zeros_like(rest[0])]*2)]))
def view2(G,yaw,pitch,S=300,sc=5000):
    pr=[(skin(p,G),acc(p['attributes']['TEXCOORD_0']),acc(p['indices']).ravel(),tex[i]) for i,p in enumerate(prims)]
    return render_mesh(pr,yaw,pitch,S=S,scale=sc)
cv2.imwrite('/tmp/gk_side.png',np.hstack([view2(pose(c,1.0),90,0) for c in (0,0.25,0.5)]+[view2(pose(0.25,1.0),20,10)]))
