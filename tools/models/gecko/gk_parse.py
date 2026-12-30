import json,struct,numpy as np,sys
def load(path):
    b=open(path,'rb').read()
    jl=struct.unpack('<I',b[12:16])[0]; j=json.loads(b[20:20+jl]); bin0=20+jl+8
    def acc(i):
        a=j['accessors'][i]; v=j['bufferViews'][a['bufferView']]
        dt={5126:'<f4',5123:'<u2',5125:'<u4',5121:'u1',5122:'<i2'}[a['componentType']]
        n={'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}[a['type']]
        off=bin0+v.get('byteOffset',0)+a.get('byteOffset',0)
        arr=np.frombuffer(b,dtype=dt,count=a['count']*n,offset=off).reshape(a['count'],n)
        return arr.astype(np.float64) if dt=='<f4' else arr.astype(np.int64)
    return j,acc
if __name__=='__main__':
    j,acc=load('/tmp/gecko_in/gecko.glb')
    print([ (n.get('name'),n.get('mesh'),n.get('skin'),n.get('children'),n.get('translation'),n.get('rotation'),n.get('scale')) for n in j['nodes'] if 'mesh' in n or 'skin' in n or n.get('name')=='Armature'])
    m=j['meshes'][0]; print('prims',len(m['primitives']),[p['material'] for p in m['primitives']],[j['materials'][p['material']]['name'] for p in m['primitives']])
    sk=j['skins'][0]; print('joints',len(sk['joints']), 'skeleton', sk.get('skeleton'))
    ibm=acc(sk['inverseBindMatrices']).reshape(-1,4,4)
    names=[j['nodes'][k]['name'] for k in sk['joints']]
    for nm,M in zip(names,ibm):
        W=np.linalg.inv(M.T)  # glTF column-major
        if nm in ('spine.004','head.002','tail.009','foot.front.L','leg.humerus.L','toe.front.L.002'): print(nm, np.round(W[:3,3],4))
    for p in m['primitives']:
        pos=acc(p['attributes']['POSITION']); print('prim pos min',pos.min(0).round(4),'max',pos.max(0).round(4), len(pos), len(acc(p['indices']))//3)
