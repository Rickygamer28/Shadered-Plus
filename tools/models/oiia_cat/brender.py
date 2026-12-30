# Blender: render an OBJ (posed in numpy) with the cat texture from given views: args obj out views(spec;spec) where spec = yaw,pitch,cx,cy,cz,scale
import bpy, sys, math, mathutils
a=sys.argv[sys.argv.index('--')+1:]
obj,out,views,texp=a[0],a[1],a[2],a[3]
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.wm.obj_import(filepath=obj, forward_axis='NEGATIVE_Z', up_axis='Y')
ob=bpy.context.selected_objects[0]
mat=bpy.data.materials.new('m'); mat.use_nodes=True; nt=mat.node_tree
bsdf=nt.nodes['Principled BSDF']; tx=nt.nodes.new('ShaderNodeTexImage'); tx.image=bpy.data.images.load(texp)
nt.links.new(tx.outputs['Color'],bsdf.inputs['Base Color']); bsdf.inputs['Roughness'].default_value=0.9
ob.data.materials.clear(); ob.data.materials.append(mat)
for p in ob.data.polygons: p.use_smooth=True
sc=bpy.context.scene; sc.render.engine='CYCLES'; sc.cycles.samples=16; sc.cycles.use_denoising=False
sc.render.resolution_x=sc.render.resolution_y=520
w=bpy.data.worlds.new('w'); sc.world=w; w.use_nodes=True; bg=w.node_tree.nodes['Background']; bg.inputs[0].default_value=(0.75,0.8,0.85,1); bg.inputs[1].default_value=0.9
L=bpy.data.lights.new('l','SUN'); L.energy=3.0; lo=bpy.data.objects.new('l',L); sc.collection.objects.link(lo); lo.rotation_euler=(0.9,0.1,0.5)
cam=bpy.data.cameras.new('c'); cam.type='ORTHO'; co=bpy.data.objects.new('c',cam); sc.collection.objects.link(co); sc.camera=co
for k,v in enumerate(views.split(';')):
    yaw,pitch,cx,cy,cz,s=map(float,v.split(','))
    # glTF (x,y,z) -> blender (x,-z,y); look direction: the cat's forward rotated by yaw, from in front
    c=mathutils.Vector((cx,-cz,cy))
    th=math.radians(yaw); ph=math.radians(pitch)
    d=mathutils.Vector((math.sin(th)*math.cos(ph), -math.cos(th)*math.cos(ph), math.sin(ph)))  # from the cat's front (-y in blender)
    co.location=c+d*200
    co.rotation_euler=(-d).to_track_quat('-Z','Y').to_euler()
    cam.ortho_scale=s; cam.clip_end=1000
    sc.render.filepath='%s_%d.png'%(out,k); bpy.ops.render.render(write_still=True)
