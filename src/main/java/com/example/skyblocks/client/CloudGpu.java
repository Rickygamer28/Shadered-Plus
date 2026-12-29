package com.example.skyblocks.client;

import com.example.skyblocks.CloudBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

/**
 * Clouds kept on the graphics card: each cloud's faces (the same vertices CloudRenderer sends, 3 layers of 4 x 4 pieces)
 * uploaded once, again only when the cloud's shape (the clouds next to it), its light or its flash changes. Each frame
 * a cloud only says it's seen; the clouds seen are drawn where the game would have drawn their vertices (when its batch
 * of them ends - CLOUDS below), in the same order (its pieces sorted far to near by the game's own sorting, again only
 * when you've moved), sunset, rain and daylight sent as settings - so the same picture. Not with a shader pack, and a
 * cloud the batch's view doesn't fit is drawn as before.
 */
final class CloudGpu {
    private static final VertexFormat FORMAT = DefaultVertexFormat.NEW_ENTITY;
    /** One face's pieces: 3 layers of 4 x 4. */
    private static final int QUADS = 48;
    private static final int FACE_BYTES = QUADS * 4 * 36;
    static ShaderInstance shader;
    private static boolean off = "1".equals(System.getenv("SKYBLOCKS_CLOUD_CPU")), said;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "cloud_gpu"), FORMAT, s -> shader = s);
        }
    }

    /**
     * What a buffer of clouds holds: one empty piece that says which batch (its first x), so when the game ends the batch
     * where it would have drawn the clouds' vertices, they're drawn instead. "translucent" in its name: a mirror's
     * buffers draw it last, as they did the clouds.
     */
    static final RenderType CLOUDS = new RenderType("skyblocks_cloud_gpu_translucent", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS,
            256, false, false, () -> {}, () -> {}) {
        @Override
        public void draw(MeshData mesh) {
            int id;
            try {
                id = (int) mesh.vertexBuffer().getFloat(0);
            } finally {
                mesh.close();
            }
            flush(id);
        }
    };

    /** A cloud as it is on the card: its key (shape, kind, flash), each face's light and where it is (-1 none). */
    private static final class Cloud {
        int key = -1;
        final int[] light = new int[6];
        final int[] face = {-1, -1, -1, -1, -1, -1};
        long seen;
    }

    /** The clouds seen in one batch: drawn with one view (the first cloud's, moved to the anchor). */
    private static final class Batch {
        final int id;
        final Matrix4f pose = new Matrix4f();
        final Matrix3f normal = new Matrix3f();
        final IntArrayList faces = new IntArrayList();
        float day, sunset, rain;
        long made;

        Batch(int id) {
            this.id = id;
        }
    }

    private static Level level;
    private static final Long2ObjectOpenHashMap<Cloud> CLOUDS_AT = new Long2ObjectOpenHashMap<>();
    private static BlockPos anchor;
    private static int vao, vbo, ibo, capacity, next;
    private static final IntArrayList FREE = new IntArrayList();
    /** Each face slot's pieces' middles (as the game finds them: between corners 0 and 2), from the anchor. */
    private static float[] middles = new float[0];
    private static int version;
    private static long sweptAt;
    private static final IdentityHashMap<VertexConsumer, Batch> BATCHES = new IdentityHashMap<>();
    private static final Int2ObjectOpenHashMap<Batch> BY_ID = new Int2ObjectOpenHashMap<>();
    private static int nextId = 1;
    // (the last order drawn: kept while nothing changed)
    private static final IntArrayList sortedFaces = new IntArrayList();
    private static final Matrix4f sortedPose = new Matrix4f();
    private static VertexSorting sortedBy;
    private static int sortedVersion = -1, indexCount;
    private static Vector3f[] centres = new Vector3f[0];
    private static IntBuffer order;

    private CloudGpu() {}

    /**
     * The cloud seen this frame: kept to draw with its batch. False (drawn on the CPU, as before) when it can't be.
     */
    static boolean queue(Level lvl, BlockPos pos, int kind, boolean flash, Matrix4f pose, Matrix3f normal, MultiBufferSource buffers,
                         float day, float sunset, float rain) {
        ShaderInstance sh = shader;
        if (off || sh == null || com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse() || !RenderSystem.isOnRenderThread()
                || buffers instanceof net.minecraft.client.renderer.OutlineBufferSource) {
            return false;
        }
        try {
            long now = Util.getMillis();
            if (lvl != level) {
                reset();
                level = lvl;
            }
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            if (anchor == null || Math.abs(eye.x - anchor.getX()) > 1024 || Math.abs(eye.y - anchor.getY()) > 1024 || Math.abs(eye.z - anchor.getZ()) > 1024) {
                reset(); // (far from where the clouds' numbers are counted from: counted from here instead, for precision)
                level = lvl;
                anchor = BlockPos.containing(eye);
            }
            sweep(now);
            VertexConsumer vc = buffers.getBuffer(CLOUDS);
            if (!(vc instanceof com.mojang.blaze3d.vertex.BufferBuilder)) {
                return false; // (a buffer something else wraps: can't tell its batches apart - as before)
            }
            Batch b = BATCHES.get(vc);
            int ax = pos.getX() - anchor.getX(), ay = pos.getY() - anchor.getY(), az = pos.getZ() - anchor.getZ();
            if (b == null) {
                b = new Batch(nextId);
                nextId = nextId >= (1 << 20) ? 1 : nextId + 1;
                b.made = now;
                // (the view for the whole batch: this cloud's, moved back to the anchor)
                b.pose.set(pose).translate(-ax, -ay, -az);
                b.normal.set(normal);
                b.day = day;
                b.sunset = sunset;
                b.rain = rain;
                BATCHES.put(vc, b);
                BY_ID.put(b.id, b);
                vc.addVertex(b.id, 0.0F, 0.0F); // (the empty piece: four corners in one spot - nothing drawn)
                vc.addVertex(b.id, 0.0F, 0.0F);
                vc.addVertex(b.id, 0.0F, 0.0F);
                vc.addVertex(b.id, 0.0F, 0.0F);
            } else if (!fits(b, pose, normal, ax, ay, az)) {
                return false; // (a view this batch's doesn't fit: as before)
            }
            Cloud c = CLOUDS_AT.get(pos.asLong());
            if (c == null) {
                c = new Cloud();
                CLOUDS_AT.put(pos.asLong(), c);
            }
            c.seen = now;
            // its shape: which of the six blocks next to it are clouds (the faces against them aren't drawn, and its
            // faces' edges thin out only where it ends) - and each face's light
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            int mask = 0;
            for (Direction d : Direction.values()) {
                if (lvl.getBlockState(m.setWithOffset(pos, d)).getBlock() instanceof CloudBlock) {
                    mask |= 1 << d.ordinal();
                }
            }
            int key = mask | (kind & 3) << 6 | (flash ? 1 << 8 : 0) | (kind >> 2) << 9; // (kind & 3: which cloud; above: its dye)
            boolean same = c.key == key;
            for (Direction d : Direction.values()) {
                int i = d.ordinal();
                int light = 0;
                if ((mask & 1 << i) == 0) {
                    int packed = LevelRenderer.getLightColor(lvl, m.setWithOffset(pos, d));
                    light = LightTexture.block(packed) | LightTexture.sky(packed) << 4;
                }
                if (c.light[i] != light) {
                    c.light[i] = light;
                    same = false;
                }
            }
            if (!same) {
                build(c, pos, key);
            }
            for (int i = 0; i < 6; i++) {
                if (c.face[i] >= 0) b.faces.add(c.face[i]);
            }
            return true;
        } catch (RuntimeException e) {
            off = true;
            SkyBlocksMod.LOGGER.warn("Shadered+ clouds: couldn't keep them on the graphics card; sent each frame from now on", e);
            return false;
        }
    }

    /** Whether the cloud's view is the batch's, moved to it (as it is for every block in a frame). */
    private static boolean fits(Batch b, Matrix4f pose, Matrix3f normal, int ax, int ay, int az) {
        Matrix4f p = b.pose;
        float ex = p.m30() + p.m00() * ax + p.m10() * ay + p.m20() * az;
        float ey = p.m31() + p.m01() * ax + p.m11() * ay + p.m21() * az;
        float ez = p.m32() + p.m02() * ax + p.m12() * ay + p.m22() * az;
        return Math.abs(ex - pose.m30()) < 1.0E-3F && Math.abs(ey - pose.m31()) < 1.0E-3F && Math.abs(ez - pose.m32()) < 1.0E-3F
                && near(p.m00(), pose.m00()) && near(p.m01(), pose.m01()) && near(p.m02(), pose.m02())
                && near(p.m10(), pose.m10()) && near(p.m11(), pose.m11()) && near(p.m12(), pose.m12())
                && near(p.m20(), pose.m20()) && near(p.m21(), pose.m21()) && near(p.m22(), pose.m22())
                && near(p.m03(), pose.m03()) && near(p.m13(), pose.m13()) && near(p.m23(), pose.m23()) && near(p.m33(), pose.m33())
                && b.normal.equals(normal, 1.0E-6F);
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 1.0E-6F;
    }

    /** The cloud's faces written again (as CloudRenderer works their corners out), each into a face slot. */
    private static final float[] GX = new float[25], GY = new float[25], GZ = new float[25], GU = new float[25], GV = new float[25];
    private static final byte[] GE = new byte[25];
    private static final short[] GH = new short[25];

    private static void build(Cloud c, BlockPos pos, int key) {
        c.key = key;
        version++;
        for (int i = 0; i < 6; i++) {
            if (c.face[i] >= 0) {
                FREE.add(c.face[i]);
                c.face[i] = -1;
            }
        }
        int mask = key & 63, kind = key >> 6 & 3, dye = key >> 9 & 31;
        boolean flash = (key & 1 << 8) != 0;
        float ox = pos.getX() - anchor.getX(), oy = pos.getY() - anchor.getY(), oz = pos.getZ() - anchor.getZ();
        ByteBuffer data = DATA == null ? DATA = MemoryUtil.memAlloc(FACE_BYTES) : DATA; // (one kept: each face cleared and filled anew)
        {
            for (Direction d : Direction.values()) {
                if ((mask & 1 << d.ordinal()) != 0) {
                    continue; // (against another cloud: inside the cloud)
                }
                int slot = slot();
                c.face[d.ordinal()] = slot;
                int light = c.light[d.ordinal()];
                Direction du = d.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
                Direction dv = d.getAxis() == Direction.Axis.Y ? Direction.SOUTH : Direction.UP;
                boolean uMinus = (mask & 1 << du.getOpposite().ordinal()) != 0, uPlus = (mask & 1 << du.ordinal()) != 0;
                boolean vMinus = (mask & 1 << dv.getOpposite().ordinal()) != 0, vPlus = (mask & 1 << dv.ordinal()) != 0;
                byte nx = (byte) (d.getStepX() * 127), ny = (byte) (d.getStepY() * 127), nz = (byte) (d.getStepZ() * 127);
                float[] gx = GX, gy = GY, gz = GZ, gu = GU, gv = GV; // (kept: every corner written anew for each face)
                byte[] ge = GE;
                short[] gh = GH;
                data.clear();
                int q = 0;
                for (int shell = 0; shell < 3; shell++) {
                    float o = shell * 0.075F;
                    float u0 = uMinus ? 0.0F : -o, u1 = uPlus ? 1.0F : 1.0F + o, v0 = vMinus ? 0.0F : -o, v1 = vPlus ? 1.0F : 1.0F + o;
                    short overlayU = (short) (kind + (flash ? 4 : 0) + dye * 8), overlayV = (short) shell;
                    for (int gi = 0; gi <= 4; gi++) {
                        for (int gj = 0; gj <= 4; gj++) {
                            float cu = Mth.lerp(gi / 4.0F, u0, u1), cv = Mth.lerp(gj / 4.0F, v0, v1);
                            float edge = 1.0F;
                            if (!uMinus) edge = Math.min(edge, (cu - u0) * 2.5F);
                            if (!uPlus) edge = Math.min(edge, (u1 - cu) * 2.5F);
                            if (!vMinus) edge = Math.min(edge, (cv - v0) * 2.5F);
                            if (!vPlus) edge = Math.min(edge, (v1 - cv) * 2.5F);
                            edge = Mth.clamp(edge, 0.0F, 1.0F);
                            float x = 0.5F + d.getStepX() * (0.5F + o) + du.getStepX() * (cu - 0.5F) + dv.getStepX() * (cv - 0.5F);
                            float y = 0.5F + d.getStepY() * (0.5F + o) + du.getStepY() * (cu - 0.5F) + dv.getStepY() * (cv - 0.5F);
                            float z = 0.5F + d.getStepZ() * (0.5F + o) + du.getStepZ() * (cu - 0.5F) + dv.getStepZ() * (cv - 0.5F);
                            int k = gi * 5 + gj;
                            gx[k] = ox + x;
                            gy[k] = oy + y;
                            gz[k] = oz + z;
                            gu[k] = pos.getX() + x;
                            gv[k] = pos.getZ() + z;
                            ge[k] = (byte) (int) (edge * 255.0F);
                            gh[k] = (short) Math.round((pos.getY() + y) * 64.0F);
                        }
                    }
                    for (int i = 0; i < 4; i++) {
                        for (int j = 0; j < 4; j++) {
                            int k0 = i * 5 + j, k1 = (i + 1) * 5 + j, k2 = (i + 1) * 5 + j + 1, k3 = i * 5 + j + 1;
                            for (int c4 = 0; c4 < 4; c4++) {
                                int k = c4 == 0 ? k0 : c4 == 1 ? k1 : c4 == 2 ? k2 : k3;
                                // Position, Color (block light, sky light, edge, -), UV0, UV1 (kind, layer), UV2 (height), Normal
                                data.putFloat(gx[k]).putFloat(gy[k]).putFloat(gz[k]);
                                data.put((byte) (light & 15)).put((byte) (light >> 4 & 15)).put(ge[k]).put((byte) 0);
                                data.putFloat(gu[k]).putFloat(gv[k]);
                                data.putShort(overlayU).putShort(overlayV);
                                data.putShort(gh[k]).putShort((short) 0);
                                data.put(nx).put(ny).put(nz).put((byte) 0);
                            }
                            int at = (slot * QUADS + q) * 3;
                            middles[at] = (gx[k0] + gx[k2]) / 2.0F;
                            middles[at + 1] = (gy[k0] + gy[k2]) / 2.0F;
                            middles[at + 2] = (gz[k0] + gz[k2]) / 2.0F;
                            q++;
                        }
                    }
                }
                data.flip();
                BufferUploader.invalidate();
                GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
                GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, (long) slot * FACE_BYTES, data);
                BufferUploader.invalidate();
            }
        }
    }

    /** One face's vertices on their way up (build): kept for the game's whole run. */
    private static ByteBuffer DATA;

    /** A free face slot; room made for more (what's there copied over) when they're all taken. */
    private static int slot() {
        if (!FREE.isEmpty()) {
            return FREE.removeInt(FREE.size() - 1);
        }
        if (next >= capacity) {
            int grown = Math.max(64, capacity * 2);
            BufferUploader.invalidate();
            int made = GlStateManager._glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, made);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) grown * FACE_BYTES, GL15.GL_STATIC_DRAW);
            if (vbo != 0) {
                GlStateManager._glBindBuffer(GL31.GL_COPY_READ_BUFFER, vbo);
                GlStateManager._glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, made);
                GL31.glCopyBufferSubData(GL31.GL_COPY_READ_BUFFER, GL31.GL_COPY_WRITE_BUFFER, 0L, 0L, (long) capacity * FACE_BYTES);
                GlStateManager._glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
                GlStateManager._glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
                GlStateManager._glDeleteBuffers(vbo);
            }
            vbo = made;
            if (vao == 0) {
                vao = GlStateManager._glGenVertexArrays();
                ibo = GlStateManager._glGenBuffers();
            }
            GlStateManager._glBindVertexArray(vao);
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            FORMAT.setupBufferState();
            GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ibo);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            middles = java.util.Arrays.copyOf(middles, grown * QUADS * 3);
            capacity = grown;
        }
        return next++;
    }

    /** A batch's clouds drawn (its pieces far to near), where the game would have drawn their vertices. */
    private static void flush(int id) {
        Batch b = BY_ID.remove(id);
        if (b == null) {
            return;
        }
        BATCHES.values().remove(b);
        ShaderInstance sh = shader;
        if (b.faces.isEmpty() || sh == null || vao == 0) {
            return;
        }
        try {
            sort(b);
            RenderType type = CloudRenderer.Types.CLOUD; // (see-through, colour only, no culling: as on the CPU)
            type.setupRenderState();
            sh.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                    Minecraft.getInstance().getWindow());
            sh.safeGetUniform("PoseMat").set(b.pose);
            sh.safeGetUniform("NormalMat").set(b.normal);
            sh.safeGetUniform("Day").set(b.day);
            // (sunset and rain as the CPU packed them: each out of 255)
            sh.safeGetUniform("SkyTint").set((int) (b.sunset * 255.0F) / 255.0F, (int) (b.rain * 255.0F) / 255.0F);
            sh.apply();
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(vao);
            RenderSystem.drawElements(GL11.GL_TRIANGLES, indexCount, GL11.GL_UNSIGNED_INT);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            sh.clear();
            type.clearRenderState();
            if (!said) {
                said = true;
                SkyBlocksMod.LOGGER.info("Shadered+ clouds: kept on the graphics card");
            }
        } catch (RuntimeException e) {
            off = true;
            SkyBlocksMod.LOGGER.warn("Shadered+ clouds: couldn't draw them from the graphics card; sent each frame from now on", e);
        }
    }

    /** The batch's pieces in the order the game would draw them (its own sorting), when anything's changed. */
    private static void sort(Batch b) {
        VertexSorting by = RenderSystem.getVertexSorting();
        if (by == sortedBy && sortedVersion == version && sortedPose.equals(b.pose) && sortedFaces.equals(b.faces)) {
            return;
        }
        sortedBy = by;
        sortedVersion = version;
        sortedPose.set(b.pose);
        sortedFaces.clear();
        sortedFaces.addAll(b.faces);
        int quads = b.faces.size() * QUADS;
        if (centres.length != quads) {
            Vector3f[] grown = new Vector3f[quads];
            for (int i = 0; i < quads; i++) {
                grown[i] = i < centres.length ? centres[i] : new Vector3f();
            }
            centres = grown;
        }
        for (int f = 0, n = 0; f < b.faces.size(); f++) {
            int at = b.faces.getInt(f) * QUADS * 3;
            for (int q = 0; q < QUADS; q++, n++, at += 3) {
                b.pose.transformPosition(middles[at], middles[at + 1], middles[at + 2], centres[n]);
            }
        }
        int[] sorted = by.sort(centres);
        if (order == null || order.capacity() < quads * 6) {
            if (order != null) MemoryUtil.memFree(order);
            order = MemoryUtil.memAllocInt(Math.max(quads * 6, 1024));
        }
        order.clear();
        for (int n : sorted) {
            int v0 = (b.faces.getInt(n / QUADS) * QUADS + n % QUADS) * 4;
            order.put(v0).put(v0 + 1).put(v0 + 2).put(v0 + 2).put(v0 + 3).put(v0);
        }
        order.flip();
        indexCount = quads * 6;
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, ibo);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, order, GL15.GL_STREAM_DRAW);
        GlStateManager._glBindVertexArray(0);
        BufferUploader.invalidate();
    }

    /** Clouds not seen for half a minute let go of; batches never drawn (their buffer thrown away) forgotten. */
    private static void sweep(long now) {
        if (now - sweptAt < 10_000L) {
            return;
        }
        sweptAt = now;
        for (Iterator<Cloud> it = CLOUDS_AT.values().iterator(); it.hasNext(); ) {
            Cloud c = it.next();
            if (now - c.seen > 30_000L) {
                for (int s : c.face) {
                    if (s >= 0) FREE.add(s);
                }
                it.remove();
            }
        }
        for (Iterator<Map.Entry<VertexConsumer, Batch>> it = BATCHES.entrySet().iterator(); it.hasNext(); ) {
            Batch b = it.next().getValue();
            if (now - b.made > 5_000L) {
                BY_ID.remove(b.id);
                it.remove();
            }
        }
    }

    /** Everything forgotten (another world; counted from a new anchor): the card's room kept, every slot free. */
    private static void reset() {
        CLOUDS_AT.clear();
        FREE.clear();
        next = 0;
        version++;
        anchor = null;
        level = null;
        BATCHES.clear();
        BY_ID.clear();
    }
}
