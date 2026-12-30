# OIIA cat model

How the companion cat's rigged model is made (run from the repository root):

1. `cut.py` (Blender's `bpy`): cuts its mouth open along its mouth line and builds the inside of its mouth (palate,
   floor, throat, teeth, tongue), writing `cut.npz`.
2. `defur.py`: mends the tabby texture where the photo was stretched round the sides of its head.
3. `rig.py`: weights the mesh to its 25 bones (a three-piece back, neck, head, jaw, tongue, ears, legs, paws, toes, a
   six-piece tail) and writes `models/complex/oiia_cat_rigged.glb`.
4. `bake_ao.py` (bpy): bakes its ambient occlusion per vertex. `upscale.py`: doubles the 1024 tabby texture with a
   super-resolution network (EDSR x2). `retexture.py`: remakes the texture at 2048 from that - real fur laid along the
   way it grows, the photo's smears put away, its shading, pink insides of its ears (and the coat masks' ear and eye
   channels). `paint_mouth.py`: paints the inside of its mouth into it.
5. `face.py`: measures its eyes and whisker pads for `client/OiiaCatFace` (`cat/oiia_cat_face.json`).

`pose.py`, `brender.py` and `view.py` preview poses (numpy skinning; a Blender render). The inside of its mouth is
painted into the texture's top right corner (pixels 896-1023 x 0-127), protected in the coat masks.
