"""Bakes the OIIA cat's ambient occlusion (how much of the sky each bit of its fur sees: darker under its body, between
its legs, in the folds of its ears) at each of its vertices, with Blender (bpy): python bake_ao.py MODEL.obj OUT.npy
(one value a vertex, in the obj's order; retexture.py lays it into the texture)."""
import bpy, sys
a = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else sys.argv[1:]
obj, out = a[0], a[1]
bpy.ops.wm.read_factory_settings(use_empty=True)
bpy.ops.wm.obj_import(filepath=obj, forward_axis="NEGATIVE_Z", up_axis="Y")
ob = bpy.context.selected_objects[0]
bpy.context.view_layer.objects.active = ob
for p in ob.data.polygons:
    p.use_smooth = True
attr = ob.data.color_attributes.new("ao", "FLOAT_COLOR", "POINT")
ob.data.color_attributes.active_color = attr
mat = bpy.data.materials.new("m")
ob.data.materials.clear()
ob.data.materials.append(mat)
sc = bpy.context.scene
sc.render.engine = "CYCLES"
sc.cycles.device = "CPU"
sc.cycles.samples = 96
sc.world = bpy.data.worlds.new("w")
sc.render.bake.target = "VERTEX_COLORS"
sc.world.light_settings.distance = 12.0
bpy.ops.object.bake(type="AO")
import numpy as np
vals = np.array([d.color[0] for d in attr.data], np.float32)
np.save(out, vals)
print("baked", out, vals.min(), vals.mean(), vals.max(), len(vals))
