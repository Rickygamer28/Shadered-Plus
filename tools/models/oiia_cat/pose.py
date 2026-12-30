import sys, json, struct; sys.path.insert(0,'/tmp/cat2'); sys.path.insert(0,'/tmp')
import numpy as np, cv2
from view import render
from gk_parse import load
j,acc=load('/home/claude/shadered_plus/src/main/resources/assets/skyblocks/models/complex/oiia_cat_rigged.glb')
p=j['meshes'][0]['primitives'][0]
P=acc(p['attributes']['POSITION']); T=acc(p['attributes']['TEXCOORD_0']); I=acc(p['indices']).reshape(-1,3)
J=acc(p['attributes']['JOINTS_0']); Wt=acc(p['attributes']['WEIGHTS_0'])
sk=j['skins'][0]; names=[j['nodes'][k]['name'] for k in sk['joints']]
ibm=acc(sk['inverseBindMatrices']).reshape(-1,4,4)
joint={n:-np.linalg.inv(m.T)[:3,3]*-1 for n,m in zip(names,ibm)}
joint={n:np.linalg.inv(m.T)[:3,3] for n,m in zip(names,ibm)}
parent={}
for ni,nd in enumerate(j['nodes']):
    for c in nd.get('children',[]): parent[j['nodes'][c]['name']]=nd['name']
tex=cv2.imread('/home/claude/shadered_plus/src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png')
def rotm(axis,deg):
    a=np.radians(deg); axis=np.array(axis,float); axis/=np.linalg.norm(axis); c,s=np.cos(a),np.sin(a); x,y,z=axis
    return np.array([[c+x*x*(1-c),x*y*(1-c)-z*s,x*z*(1-c)+y*s],[y*x*(1-c)+z*s,c+y*y*(1-c),y*z*(1-c)-x*s],[z*x*(1-c)-y*s,z*y*(1-c)+x*s,c+z*z*(1-c)]])
def local(name,spec):
    M=np.eye(4); at=joint[name]
    R=np.eye(3)
    for ax,deg in spec.get('rot',[]): R=R@rotm(ax,deg)
    S=np.diag(spec.get('scale',(1,1,1)))
    M[:3,:3]=R@S; M[:3,3]=at-R@S@at
    return M
def pose(spec):
    G={}
    def g(n):
        if n in G: return G[n]
        L=local(n,spec.get(n,{}))
        G[n]=L if n not in parent or parent[n] not in names else g(parent[n])@L
        return G[n]
    Ms=np.array([g(n) for n in names])
    Ph=np.c_[P,np.ones(len(P))]; out=np.zeros((len(P),3))
    for k in range(4): out+=Wt[:,k:k+1]*np.einsum('nij,nj->ni',Ms[J[:,k]],Ph)[:,:3]
    return out
FWD=np.array([np.sin(np.radians(-28.7)),0,np.cos(np.radians(-28.7))]); RIGHT=np.array([np.cos(np.radians(-28.7)),0,-np.sin(np.radians(-28.7))])
def obj(Q,path,mask=None):
    with open(path,'w') as f:
        for v in Q: f.write('v %.5f %.5f %.5f\n'%tuple(v))
        for t in T: f.write('vt %.6f %.6f\n'%(t[0],1-t[1]))
        tris=I if mask is None else I[mask]
        for t in tris: f.write('f %d/%d %d/%d %d/%d\n'%(t[0]+1,t[0]+1,t[1]+1,t[1]+1,t[2]+1,t[2]+1))
def shot(Q,name,views,texp='/home/claude/shadered_plus/src/main/resources/assets/skyblocks/textures/entity/oiia_cat_tabby.png'):
    import subprocess
    obj(Q,'/tmp/cat2/_p.obj')
    subprocess.run(['/tmp/bpyenv/bin/python','/tmp/cat2/brender.py','--','/tmp/cat2/_p.obj','/tmp/cat2/'+name,views,texp],capture_output=True)
    ims=[cv2.imread('/tmp/cat2/%s_%d.png'%(name,k)) for k in range(len(views.split(';')))]
    cv2.imwrite('/tmp/cat2/%s.png'%name,np.hstack(ims))
