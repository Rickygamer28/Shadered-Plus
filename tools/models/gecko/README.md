# Terrarium gecko

The model is the house gecko (Hemidactylus) scan by Digital Life (digitallife3d.org). The scripts here turn it into what
the mod ships:

- `gk_export.py` (run with Blender's `bpy`): decimates the body, keeps the eyes, and writes `geo/gecko.glb` (60 bones,
  ≤4 weights a vertex) and the textures `gecko_house.png` and `gecko_eye.png`.
- `gk_uv.py` and `gk_masks.py`: measure the model in UV space (where its back is, its spots, a crested gecko's stripe,
  its tail bands) and write `textures/entity/gecko_masks.png`.
- `gk_skins.py`: previews the other skins (leopard, crested, tokay, albino); `client/GeckoSkins` makes them the same way
  in game.
- `gk_rig.py`: previews `client/GeckoRig`'s walk, sleep, stalk and lunge poses (`gk_parse.py` and `gk_render.py`: a
  small glb reader and rasteriser).
