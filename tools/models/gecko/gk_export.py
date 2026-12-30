import bpy
bpy.ops.wm.open_mainfile(filepath='/tmp/gecko_in/x/source/H_platyuru_texturing_07.blend')
arm=bpy.data.objects['Armature']; body=bpy.data.objects['H_platyuru_body']
arm.data.pose_position='REST'
arm.animation_data_clear() if arm.animation_data else None
for pb in arm.pose.bones:
    pb.matrix_basis.identity()
    for c in list(pb.constraints): pb.constraints.remove(c)
bpy.context.view_layer.update()
# decimate the body (keeps its vertex groups)
vl=bpy.context.view_layer
for o in bpy.data.objects: o.select_set(False)
vl.objects.active=body; body.select_set(True)
m=body.modifiers.new('dec','DECIMATE'); m.ratio=0.27; m.use_collapse_triangulate=True
bpy.ops.object.modifier_move_to_index(modifier='dec', index=0)
bpy.ops.object.modifier_apply(modifier='dec')
print('body tris', sum(len(p.vertices)-2 for p in body.data.polygons), 'verts', len(body.data.vertices))
# the eyes: into the body, on its head bone
for en in ['H_platyuru_eye_L','H_platyuru_eye_R']:
    e=bpy.data.objects[en]
    mw=e.matrix_world.copy()
    e.parent=None; e.matrix_world=mw
    for mod in list(e.modifiers): e.modifiers.remove(mod)
    for g in list(e.vertex_groups): e.vertex_groups.remove(g)
    g=e.vertex_groups.new(name='head.002'); g.add(list(range(len(e.data.vertices))),1.0,'REPLACE')
    md=e.modifiers.new('dec','DECIMATE'); md.ratio=0.4
    for o in bpy.data.objects: o.select_set(False)
    vl.objects.active=e; e.select_set(True); bpy.ops.object.modifier_apply(modifier='dec')
    e.parent=arm; e.matrix_parent_inverse=arm.matrix_world.inverted()
    am=e.modifiers.new('Armature','ARMATURE'); am.object=arm
for o in bpy.data.objects: o.select_set(False)
for n in ['H_platyuru_eye_L','H_platyuru_eye_R','H_platyuru_body']: bpy.data.objects[n].select_set(True)
vl.objects.active=body
bpy.ops.object.join()
print('joined tris', sum(len(p.vertices)-2 for p in body.data.polygons), [mm.name for mm in body.data.materials])
# limit weights to 4 and normalise
for o in bpy.data.objects: o.select_set(False)
body.select_set(True); vl.objects.active=body
bpy.ops.object.vertex_group_limit_total(group_select_mode='ALL', limit=4)
bpy.ops.object.vertex_group_normalize_all(group_select_mode='ALL', lock_active=False)
for mat in bpy.data.materials:
    if mat.use_nodes:
        for n in list(mat.node_tree.nodes):
            if n.type=='TEX_IMAGE': n.image=None
bpy.ops.object.select_all(action='SELECT')
bpy.ops.export_scene.gltf(filepath='/tmp/gecko_in/gecko.glb', export_format='GLB', use_selection=True, export_animations=False, export_skins=True,
    export_influence_nb=4, export_image_format='NONE', export_def_bones=False, export_yup=True, export_apply=False, export_morph=False, export_texcoords=True, export_normals=True)
print('done')
