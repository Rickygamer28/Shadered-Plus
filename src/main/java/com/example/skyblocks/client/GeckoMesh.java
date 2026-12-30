package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The terrarium's gecko (assets/skyblocks/geo/gecko.glb: a flat-tailed house gecko scanned by Digital Life - its body
 * thinned to some 7,500 triangles, its eyes on its head bone, by tools/models/gecko): its skin (the body, the eyes) and
 * its skeleton - a spine of four, a head and throat, four legs down to the toes, a tail of nine - posed from code
 * (GeckoRig) and skinned here, on the CPU, then drawn as the game's cut-out entities are. Its units: metres; +z its
 * front, +y up, its feet on y = 0, its middle at the origin.
 */
final class GeckoMesh {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "geo/gecko.glb");
    static final ResourceLocation EYE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/gecko_eye.png");

    /** One part (the body; the eyes): its vertices and triangles. */
    private static final class Part {
        float[] pos, nor, uv, weights, skinned, skinnedNor;
        int[] joints, indices;
    }

    private final Part[] parts;
    /** Bone name -> index (the skin's order); each bone's parent (-1 none) and joint (model space, at rest). */
    final Map<String, Integer> bones = new HashMap<>();
    final int[] parent;
    final float[][] joint;

    private GeckoMesh(Part[] parts, int bones) {
        this.parts = parts;
        this.parent = new int[bones];
        this.joint = new float[bones][];
    }

    private static GeckoMesh loaded;
    private static boolean failed;

    @Nullable
    static GeckoMesh get() {
        if (loaded == null && !failed) {
            try {
                loaded = load();
            } catch (Exception e) {
                failed = true;
                SkyBlocksMod.LOGGER.warn("Shadered+ terrarium: couldn't load its gecko ({}): {}", MODEL, e.toString());
            }
        }
        return loaded;
    }

    private static GeckoMesh load() throws Exception {
        byte[] glb;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MODEL)) {
            glb = in.readAllBytes();
        }
        ByteBuffer b = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN);
        int jsonLen = b.getInt(12);
        JsonObject gltf = JsonParser.parseString(new String(glb, 20, jsonLen, StandardCharsets.UTF_8)).getAsJsonObject();
        int bin = 20 + jsonLen + 8;
        JsonArray prims = gltf.getAsJsonArray("meshes").get(0).getAsJsonObject().getAsJsonArray("primitives");
        Part[] parts = new Part[prims.size()];
        for (int i = 0; i < parts.length; i++) {
            JsonObject prim = prims.get(i).getAsJsonObject(), attrs = prim.getAsJsonObject("attributes");
            Part p = new Part();
            p.pos = floats(gltf, b, bin, attrs.get("POSITION").getAsInt());
            p.nor = floats(gltf, b, bin, attrs.get("NORMAL").getAsInt());
            p.uv = floats(gltf, b, bin, attrs.get("TEXCOORD_0").getAsInt());
            p.joints = ints(gltf, b, bin, attrs.get("JOINTS_0").getAsInt());
            p.weights = floats(gltf, b, bin, attrs.get("WEIGHTS_0").getAsInt());
            p.indices = ints(gltf, b, bin, prim.get("indices").getAsInt());
            p.skinned = new float[p.pos.length];
            p.skinnedNor = new float[p.nor.length];
            parts[i] = p;
        }
        JsonObject skin = gltf.getAsJsonArray("skins").get(0).getAsJsonObject();
        JsonArray nodes = gltf.getAsJsonArray("nodes"), joints = skin.getAsJsonArray("joints");
        GeckoMesh mesh = new GeckoMesh(parts, joints.size());
        Map<Integer, Integer> nodeToBone = new HashMap<>();
        for (int i = 0; i < joints.size(); i++) {
            int node = joints.get(i).getAsInt();
            nodeToBone.put(node, i);
            mesh.bones.put(nodes.get(node).getAsJsonObject().get("name").getAsString(), i);
        }
        java.util.Arrays.fill(mesh.parent, -1);
        for (int n = 0; n < nodes.size(); n++) {
            JsonObject node = nodes.get(n).getAsJsonObject();
            if (!node.has("children") || !nodeToBone.containsKey(n)) continue;
            for (var c : node.getAsJsonArray("children")) {
                Integer child = nodeToBone.get(c.getAsInt());
                if (child != null) mesh.parent[child] = nodeToBone.get(n);
            }
        }
        // each joint: where the bone's inverse bind matrix takes the origin from (its bind matrix's translation)
        float[] ibm = floats(gltf, b, bin, skin.get("inverseBindMatrices").getAsInt());
        for (int i = 0; i < joints.size(); i++) {
            Matrix4f m = new Matrix4f().set(ibm, i * 16).invert();
            mesh.joint[i] = new float[] {m.m30(), m.m31(), m.m32()};
        }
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

    private static int start(JsonObject gltf, JsonObject acc, int bin) {
        JsonObject view = gltf.getAsJsonArray("bufferViews").get(acc.get("bufferView").getAsInt()).getAsJsonObject();
        return bin + (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0) + (acc.has("byteOffset") ? acc.get("byteOffset").getAsInt() : 0);
    }

    private static float[] floats(JsonObject gltf, ByteBuffer b, int bin, int accessor) {
        JsonObject acc = gltf.getAsJsonArray("accessors").get(accessor).getAsJsonObject();
        int n = count(acc), at = start(gltf, acc, bin);
        float[] out = new float[n];
        for (int i = 0; i < n; i++) out[i] = b.getFloat(at + i * 4);
        return out;
    }

    private static int[] ints(JsonObject gltf, ByteBuffer b, int bin, int accessor) {
        JsonObject acc = gltf.getAsJsonArray("accessors").get(accessor).getAsJsonObject();
        int n = count(acc), at = start(gltf, acc, bin), type = acc.get("componentType").getAsInt();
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

    private final Matrix4f[] posed = new Matrix4f[0];
    private Matrix4f[] pm = new Matrix4f[0];
    private Matrix3f[] pn = new Matrix3f[0];

    /** Skins it with these bone matrices (model space at rest -> posed) and draws it with this pose: its body in skin, its eyes. */
    void render(PoseStack.Pose pose, MultiBufferSource buffers, Matrix4f[] boneMats, ResourceLocation skin, int light, int overlay) {
        int n = boneMats.length;
        if (pm.length < n) {
            pm = new Matrix4f[n];
            pn = new Matrix3f[n];
            for (int i = 0; i < n; i++) {
                pm[i] = new Matrix4f();
                pn[i] = new Matrix3f();
            }
        }
        for (int i = 0; i < n; i++) {
            pose.pose().mul(boneMats[i], pm[i]);
            pose.normal().mul(boneMats[i].get3x3(pn[i]), pn[i]);
        }
        boolean triangles = !(buffers instanceof net.minecraft.client.renderer.OutlineBufferSource)
                && !com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse();
        for (int k = 0; k < parts.length; k++) {
            Part p = parts[k];
            skin(p);
            ResourceLocation tex = k == 0 ? skin : EYE;
            VertexConsumer vc = buffers.getBuffer(triangles ? OiiaCatMesh.Types.triangles(tex) : RenderType.entityCutoutNoCull(tex));
            int[] idx = p.indices;
            for (int t = 0; t + 2 < idx.length; t += 3) {
                vertex(vc, p, idx[t], light, overlay);
                vertex(vc, p, idx[t + 1], light, overlay);
                vertex(vc, p, idx[t + 2], light, overlay);
                if (!triangles) vertex(vc, p, idx[t + 2], light, overlay);
            }
        }
    }

    private void skin(Part p) {
        int n = p.pos.length / 3;
        float[] pos = p.pos, nor = p.nor, w = p.weights, out = p.skinned, outN = p.skinnedNor;
        int[] j = p.joints;
        for (int v = 0; v < n; v++) {
            float x = pos[v * 3], y = pos[v * 3 + 1], z = pos[v * 3 + 2], nx = nor[v * 3], ny = nor[v * 3 + 1], nz = nor[v * 3 + 2];
            float ox = 0, oy = 0, oz = 0, onx = 0, ony = 0, onz = 0, total = 0;
            for (int k = 0; k < 4; k++) {
                float wt = w[v * 4 + k];
                if (wt <= 0) continue;
                int b = j[v * 4 + k];
                if (b < 0 || b >= pm.length) continue;
                Matrix4f m = pm[b];
                Matrix3f q = pn[b];
                ox += wt * (m.m00() * x + m.m10() * y + m.m20() * z + m.m30());
                oy += wt * (m.m01() * x + m.m11() * y + m.m21() * z + m.m31());
                oz += wt * (m.m02() * x + m.m12() * y + m.m22() * z + m.m32());
                onx += wt * (q.m00() * nx + q.m10() * ny + q.m20() * nz);
                ony += wt * (q.m01() * nx + q.m11() * ny + q.m21() * nz);
                onz += wt * (q.m02() * nx + q.m12() * ny + q.m22() * nz);
                total += wt;
            }
            if (total > 0 && total != 1.0F) {
                ox /= total;
                oy /= total;
                oz /= total;
            }
            float len = (float) Math.sqrt(onx * onx + ony * ony + onz * onz);
            if (len > 1e-6F) {
                onx /= len;
                ony /= len;
                onz /= len;
            }
            out[v * 3] = ox;
            out[v * 3 + 1] = oy;
            out[v * 3 + 2] = oz;
            outN[v * 3] = onx;
            outN[v * 3 + 1] = ony;
            outN[v * 3 + 2] = onz;
        }
    }

    private static void vertex(VertexConsumer vc, Part p, int v, int light, int overlay) {
        vc.addVertex(p.skinned[v * 3], p.skinned[v * 3 + 1], p.skinned[v * 3 + 2], -1, p.uv[v * 2], p.uv[v * 2 + 1], overlay, light,
                p.skinnedNor[v * 3], p.skinnedNor[v * 3 + 1], p.skinnedNor[v * 3 + 2]);
    }
}
