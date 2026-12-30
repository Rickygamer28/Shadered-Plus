package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The rigged OIIA cat (models/complex/oiia_cat_rigged.glb, tools/models/oiia_cat/rig.py) skinned here, on the CPU,
 * and drawn as Minecraft draws entities: each vertex moved by its bones' matrices (blended by its weights), with the
 * model's own texture, lit by the world's light. (Shadered's own skinning draws this model torn apart, so the cat is
 * skinned here instead.)
 */
final class OiiaCatMesh {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "models/complex/oiia_cat_rigged.glb");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "oiia_cat_rigged");

    private final float[] pos, nor, uv, weights;
    private final int[] joints, indices;
    /** Bone name -> its index (the skin's joint order). */
    final Map<String, Integer> bones = new HashMap<>();
    private final float[] skinned, skinnedNor;

    private OiiaCatMesh(float[] pos, float[] nor, float[] uv, int[] joints, float[] weights, int[] indices) {
        this.pos = pos;
        this.nor = nor;
        this.uv = uv;
        this.joints = joints;
        this.weights = weights;
        this.indices = indices;
        this.skinned = new float[pos.length];
        this.skinnedNor = new float[nor.length];
    }

    private static OiiaCatMesh loaded;
    private static boolean failed;

    /** The mesh (loaded the first time), or null if it couldn't be. */
    @Nullable
    static OiiaCatMesh get() {
        if (loaded == null && !failed) {
            try {
                loaded = load();
            } catch (Exception e) {
                failed = true;
                SkyBlocksMod.LOGGER.warn("OIIA cat rig: couldn't load {}: {}", MODEL, e.toString());
            }
        }
        return loaded;
    }

    private static OiiaCatMesh load() throws Exception {
        byte[] glb;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MODEL)) {
            glb = in.readAllBytes();
        }
        ByteBuffer b = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLen = b.getInt(12);
        JsonObject gltf = JsonParser.parseString(new String(glb, 20, jsonLen, StandardCharsets.UTF_8)).getAsJsonObject();
        int binStart = 20 + jsonLen + 8;
        JsonObject prim = gltf.getAsJsonArray("meshes").get(0).getAsJsonObject().getAsJsonArray("primitives").get(0).getAsJsonObject();
        JsonObject attrs = prim.getAsJsonObject("attributes");
        float[] pos = floats(gltf, b, binStart, attrs.get("POSITION").getAsInt());
        float[] nor = floats(gltf, b, binStart, attrs.get("NORMAL").getAsInt());
        float[] uv = floats(gltf, b, binStart, attrs.get("TEXCOORD_0").getAsInt());
        int[] joints = ints(gltf, b, binStart, attrs.get("JOINTS_0").getAsInt());
        float[] weights = floats(gltf, b, binStart, attrs.get("WEIGHTS_0").getAsInt());
        int[] indices = ints(gltf, b, binStart, prim.get("indices").getAsInt());
        OiiaCatMesh mesh = new OiiaCatMesh(pos, nor, uv, joints, weights, indices);
        JsonArray nodes = gltf.getAsJsonArray("nodes");
        JsonArray skinJoints = gltf.getAsJsonArray("skins").get(0).getAsJsonObject().getAsJsonArray("joints");
        for (int i = 0; i < skinJoints.size(); i++) {
            mesh.bones.put(nodes.get(skinJoints.get(i).getAsInt()).getAsJsonObject().get("name").getAsString(), i);
        }
        // its texture: the picture inside the file
        JsonObject image = gltf.getAsJsonArray("images").get(0).getAsJsonObject();
        JsonObject view = gltf.getAsJsonArray("bufferViews").get(image.get("bufferView").getAsInt()).getAsJsonObject();
        int off = binStart + (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0), len = view.get("byteLength").getAsInt();
        NativeImage img = NativeImage.read(new java.io.ByteArrayInputStream(glb, off, len));
        Minecraft.getInstance().getTextureManager().register(TEXTURE, new DynamicTexture(img));
        return mesh;
    }

    private static int count(JsonObject acc) {
        return acc.get("count").getAsInt() * switch (acc.get("type").getAsString()) {
            case "VEC2" -> 2;
            case "VEC3" -> 3;
            case "VEC4" -> 4;
            case "MAT4" -> 16;
            default -> 1;
        };
    }

    private static int start(JsonObject gltf, JsonObject acc, int binStart) {
        JsonObject view = gltf.getAsJsonArray("bufferViews").get(acc.get("bufferView").getAsInt()).getAsJsonObject();
        return binStart + (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0) + (acc.has("byteOffset") ? acc.get("byteOffset").getAsInt() : 0);
    }

    private static float[] floats(JsonObject gltf, ByteBuffer b, int binStart, int accessor) {
        JsonObject acc = gltf.getAsJsonArray("accessors").get(accessor).getAsJsonObject();
        int n = count(acc), at = start(gltf, acc, binStart);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) {
            out[i] = b.getFloat(at + i * 4);
        }
        return out;
    }

    private static int[] ints(JsonObject gltf, ByteBuffer b, int binStart, int accessor) {
        JsonObject acc = gltf.getAsJsonArray("accessors").get(accessor).getAsJsonObject();
        int n = count(acc), at = start(gltf, acc, binStart), type = acc.get("componentType").getAsInt();
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            out[i] = switch (type) {
                case 5121 -> b.get(at + i) & 0xFF;
                case 5123 -> b.getShort(at + i * 2) & 0xFFFF;
                default -> b.getInt(at + i * 4);
            };
        }
        return out;
    }

    /** Skins the mesh with these bone matrices (by bone index: model space at rest -> posed) and draws it with this pose. */
    /** Each bone with the pose put on it (and the pose's own normal turn): worked out once a draw, not per vertex. */
    private Matrix4f[] posed = new Matrix4f[0];
    private Matrix3f[] posedNor = new Matrix3f[0];

    void render(PoseStack.Pose pose, MultiBufferSource buffers, Matrix4f[] boneMats, int light, int overlay) {
        render(pose, buffers, boneMats, light, overlay, OiiaCatCoats.texture(0));
    }

    /** As render, in a coat's texture (OiiaCatCoats). */
    void render(PoseStack.Pose pose, MultiBufferSource buffers, Matrix4f[] boneMats, int light, int overlay, ResourceLocation texture) {
        // posed on the graphics card when it can be (drawn as the game draws its entities, but its mesh uploaded once and
        // only its bones sent): not when it glows (the outline needs its vertices) nor with a shader pack (drawn through
        // the pack, as the game's own entities are) - then here, on the CPU, as ever
        if (!(buffers instanceof net.minecraft.client.renderer.OutlineBufferSource)
                && !com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse() && drawOnGpu(pose, boneMats, light, overlay, texture)) {
            return;
        }
        int bones = boneMats.length;
        if (posed.length < bones + 1) {
            posed = new Matrix4f[bones + 1];
            posedNor = new Matrix3f[bones + 1];
            for (int b = 0; b <= bones; b++) {
                posed[b] = new Matrix4f();
                posedNor[b] = new Matrix3f();
            }
        }
        // (slot 'bones': no bone - the pose alone)
        Matrix4f pm = pose.pose();
        Matrix3f pn = pose.normal();
        for (int b = 0; b <= bones; b++) {
            Matrix4f bm = b < bones ? boneMats[b] : null;
            if (bm == null) {
                posed[b].set(pm);
                posedNor[b].set(pn);
            } else {
                pm.mul(bm, posed[b]);
                pn.mul(bm.get3x3(posedNor[b]), posedNor[b]);
            }
        }
        int n = pos.length / 3;
        for (int v = 0; v < n; v++) {
            float x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2];
            float nx = nor[v * 3], ny = nor[v * 3 + 1], nz = nor[v * 3 + 2];
            float ox = 0, oy = 0, oz = 0, onx = 0, ony = 0, onz = 0, total = 0;
            for (int k = 0; k < 4; k++) {
                float w = weights[v * 4 + k];
                if (w <= 0) {
                    continue;
                }
                int j = joints[v * 4 + k];
                int slot = j < bones && j >= 0 && boneMats[j] != null ? j : bones;
                Matrix4f bm = posed[slot];
                Matrix3f bn = posedNor[slot];
                ox += w * (bm.m00() * x + bm.m10() * y + bm.m20() * z + bm.m30());
                oy += w * (bm.m01() * x + bm.m11() * y + bm.m21() * z + bm.m31());
                oz += w * (bm.m02() * x + bm.m12() * y + bm.m22() * z + bm.m32());
                onx += w * (bn.m00() * nx + bn.m10() * ny + bn.m20() * nz);
                ony += w * (bn.m01() * nx + bn.m11() * ny + bn.m21() * nz);
                onz += w * (bn.m02() * nx + bn.m12() * ny + bn.m22() * nz);
                total += w;
            }
            if (total < 0.01F) {
                Matrix4f bm = posed[bones];
                Matrix3f bn = posedNor[bones];
                ox = bm.m00() * x + bm.m10() * y + bm.m20() * z + bm.m30();
                oy = bm.m01() * x + bm.m11() * y + bm.m21() * z + bm.m31();
                oz = bm.m02() * x + bm.m12() * y + bm.m22() * z + bm.m32();
                onx = bn.m00() * nx + bn.m10() * ny + bn.m20() * nz;
                ony = bn.m01() * nx + bn.m11() * ny + bn.m21() * nz;
                onz = bn.m02() * nx + bn.m12() * ny + bn.m22() * nz;
            } else if (total != 1.0F) {
                ox /= total;
                oy /= total;
                oz /= total;
            }
            float len = (float) Math.sqrt(onx * onx + ony * ony + onz * onz);
            if (len > 1.0E-6F) {
                onx /= len;
                ony /= len;
                onz /= len;
            }
            skinned[v * 3] = ox;
            skinned[v * 3 + 1] = oy;
            skinned[v * 3 + 2] = oz;
            skinnedNor[v * 3] = onx;
            skinnedNor[v * 3 + 1] = ony;
            skinnedNor[v * 3 + 2] = onz;
        }
        // as triangles (a quarter fewer vertices than as quads with a corner twice) - but as quads when it glows (the
        // glowing outline is drawn as quads) and with a shader pack (drawn as the game's own entities are, as ever)
        boolean triangles = !(buffers instanceof net.minecraft.client.renderer.OutlineBufferSource)
                && !com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse();
        VertexConsumer vc = buffers.getBuffer(triangles ? Types.triangles(texture) : RenderType.entityCutoutNoCull(texture));
        for (int t = 0; t + 2 < indices.length; t += 3) {
            vertex(vc, indices[t], light, overlay);
            vertex(vc, indices[t + 1], light, overlay);
            vertex(vc, indices[t + 2], light, overlay);
            if (!triangles) {
                vertex(vc, indices[t + 2], light, overlay); // (a triangle, as a quad with its last corner twice)
            }
        }
    }

    // ---- posed on the graphics card ----

    /** The mesh as uploaded: where, its bones (numbers, as bytes), its texture spot, its weights (out of 32767), its normal. */
    static final com.mojang.blaze3d.vertex.VertexFormat GPU_FORMAT = com.mojang.blaze3d.vertex.VertexFormat.builder()
            .add("Position", com.mojang.blaze3d.vertex.VertexFormatElement.POSITION)
            .add("Joints", com.mojang.blaze3d.vertex.VertexFormatElement.COLOR)
            .add("UV0", com.mojang.blaze3d.vertex.VertexFormatElement.UV0)
            .add("Weights01", com.mojang.blaze3d.vertex.VertexFormatElement.UV1)
            .add("Weights23", com.mojang.blaze3d.vertex.VertexFormatElement.UV2)
            .add("Normal", com.mojang.blaze3d.vertex.VertexFormatElement.NORMAL)
            .padding(1)
            .build();
    private static final int MAX_GPU_BONES = 32; // (Bones[32] in the shader)
    static net.minecraft.client.renderer.ShaderInstance gpuShader;
    private static net.minecraft.client.renderer.ShaderInstance bonesFor;
    private static int bonesAt = -1;
    private static boolean gpuOff = "1".equals(System.getenv("SKYBLOCKS_CAT_CPU")), gpuSaid;
    private static final java.nio.FloatBuffer BONE_BUF = org.lwjgl.BufferUtils.createFloatBuffer(MAX_GPU_BONES * 16);
    private com.mojang.blaze3d.vertex.VertexBuffer gpuMesh;

    @net.neoforged.fml.common.EventBusSubscriber(modid = com.example.skyblocks.SkyBlocksMod.MOD_ID,
            bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @net.neoforged.bus.api.SubscribeEvent
        public static void register(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "oiia_cat_skinned"), GPU_FORMAT,
                    s -> gpuShader = s);
        }
    }

    /** The mesh, uploaded once (every triangle's three corners, as it's drawn). */
    private void uploadGpuMesh() {
        int n = indices.length;
        try (com.mojang.blaze3d.vertex.ByteBufferBuilder bytes = new com.mojang.blaze3d.vertex.ByteBufferBuilder(n * GPU_FORMAT.getVertexSize())) {
            com.mojang.blaze3d.vertex.BufferBuilder bb = new com.mojang.blaze3d.vertex.BufferBuilder(bytes,
                    com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, GPU_FORMAT);
            for (int t = 0; t + 2 < n; t += 3) {
                for (int c = 0; c < 3; c++) {
                    int v = indices[t + c];
                    int[] w = new int[4];
                    int[] j = new int[4];
                    for (int k = 0; k < 4; k++) {
                        float wk = weights[v * 4 + k];
                        int jk = joints[v * 4 + k];
                        // (a bone the mesh names past those it has: as the CPU did, the pose alone - shown by a number
                        // past every bone; a weight of nothing: left out)
                        w[k] = wk <= 0 ? 0 : Math.max(1, Math.round(Math.min(wk, 1.0F) * 32767.0F));
                        j[k] = jk < 0 || jk > 254 ? 255 : jk;
                    }
                    bb.addVertex(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2]).setColor(j[0], j[1], j[2], j[3])
                            .setUv(uv[v * 2], uv[v * 2 + 1]).setUv1(w[0], w[1]).setUv2(w[2], w[3])
                            .setNormal(nor[v * 3], nor[v * 3 + 1], nor[v * 3 + 2]);
                }
            }
            com.mojang.blaze3d.vertex.VertexBuffer vb = new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC);
            vb.bind();
            vb.upload(bb.buildOrThrow());
            com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            gpuMesh = vb;
        }
    }

    /** Draws the cat posed on the graphics card; false (and drawn on the CPU) when it can't be. */
    private boolean drawOnGpu(PoseStack.Pose pose, Matrix4f[] boneMats, int light, int overlay, ResourceLocation texture) {
        net.minecraft.client.renderer.ShaderInstance sh = gpuShader;
        if (gpuOff || sh == null || boneMats.length > MAX_GPU_BONES || !com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) {
            return false;
        }
        try {
            if (sh != bonesFor) { // (a new shader: after a resource reload)
                bonesFor = sh;
                bonesAt = org.lwjgl.opengl.GL20.glGetUniformLocation(sh.getId(), "Bones");
                if (bonesAt < 0) {
                    gpuOff = true;
                    com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Shadered+ OIIA cat: its shader has no bones; posed on the CPU");
                    return false;
                }
            }
            if (gpuMesh == null || gpuMesh.isInvalid()) {
                uploadGpuMesh();
            }
            RenderType type = Types.triangles(texture); // (its texture, light, hurt tint, depth, no culling: as on the CPU)
            type.setupRenderState();
            sh.setDefaultUniforms(com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix(),
                    com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
            sh.safeGetUniform("PoseMat").set(pose.pose());
            sh.safeGetUniform("PoseNormal").set(pose.normal());
            sh.safeGetUniform("LightUV").set(light & 0xFFFF, light >> 16 & 0xFFFF);
            sh.safeGetUniform("OverlayUV").set(overlay & 0xFFFF, overlay >> 16 & 0xFFFF);
            sh.safeGetUniform("BoneCount").set(boneMats.length);
            sh.apply();
            for (int b = 0; b < boneMats.length; b++) {
                boneMats[b].get(b * 16, BONE_BUF);
            }
            BONE_BUF.limit(boneMats.length * 16).position(0);
            if (boneMats.length > 0) {
                org.lwjgl.opengl.GL20.glUniformMatrix4fv(bonesAt, false, BONE_BUF);
            }
            BONE_BUF.clear();
            gpuMesh.bind();
            gpuMesh.draw();
            com.mojang.blaze3d.vertex.VertexBuffer.unbind();
            sh.clear();
            type.clearRenderState();
            if (!gpuSaid) {
                gpuSaid = true;
                com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ OIIA cat: posed on the graphics card");
            }
            return true;
        } catch (RuntimeException e) {
            gpuOff = true;
            com.example.skyblocks.SkyBlocksMod.LOGGER.warn("Shadered+ OIIA cat: couldn't pose it on the graphics card; on the CPU from now on", e);
            return false;
        }
    }

    /** The cat as the game's cut-out entities are drawn (the same shader, texture, light, hurt tint, no culling), in triangles. */
    abstract static class Types extends RenderType {
        private static final java.util.Map<ResourceLocation, RenderType> BY_TEXTURE = new java.util.HashMap<>();

        /** (One for each coat's texture.) */
        static RenderType triangles(ResourceLocation texture) {
            return BY_TEXTURE.computeIfAbsent(texture, t -> create("skyblocks_oiia_cat_triangles", com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY,
                    com.mojang.blaze3d.vertex.VertexFormat.Mode.TRIANGLES, 1536, true, false,
                    CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_CUTOUT_NO_CULL_SHADER)
                            .setTextureState(new TextureStateShard(t, false, false)).setTransparencyState(NO_TRANSPARENCY)
                            .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY).createCompositeState(false)));
        }

        private Types(String name, com.mojang.blaze3d.vertex.VertexFormat format, com.mojang.blaze3d.vertex.VertexFormat.Mode mode,
                      int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    /**
     * (already in the pose's space: skinned with it) The whole vertex in one call: the game's buffer writes it straight
     * into memory in one go (its fast way), instead of a property at a time - the same vertex.
     */
    private void vertex(VertexConsumer vc, int v, int light, int overlay) {
        vc.addVertex(skinned[v * 3], skinned[v * 3 + 1], skinned[v * 3 + 2], -1, uv[v * 2], uv[v * 2 + 1], overlay, light,
                skinnedNor[v * 3], skinnedNor[v * 3 + 1], skinnedNor[v * 3 + 2]);
    }
}
