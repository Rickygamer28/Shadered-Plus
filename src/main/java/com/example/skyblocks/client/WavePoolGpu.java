package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.WaveMachineBlockEntity;
import com.example.skyblocks.WavePool;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * The wave pool with its waves worked out on the graphics card (wave_pool_gpu.vsh: the same heights, slopes and foam
 * WaveMachineRenderer works out on the CPU). Each pool's grid is uploaded once (again when its shape changes), with a
 * small picture of how far each cell is from the edge and one of its light; each frame only the wave's settings and
 * clock go, and the order its squares are drawn in - far to near, as the game sorts see-through quads - when you've
 * moved. Not with a shader pack (drawn through it, as ever).
 */
final class WavePoolGpu {
    /** A grid corner: where (from the machine), the world's x, z, its point on the grid, the cell its square is in. */
    static final VertexFormat FORMAT = VertexFormat.builder()
            .add("Position", VertexFormatElement.POSITION)
            .add("UV0", VertexFormatElement.UV0)
            .add("Grid", VertexFormatElement.UV1)
            .add("Cell", VertexFormatElement.UV2)
            .build();
    private static final int STEPS = 3;
    static ShaderInstance shader;
    private static boolean off = "1".equals(System.getenv("SKYBLOCKS_WAVE_CPU")), said;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "wave_pool_gpu"), FORMAT, s -> shader = s);
        }
    }

    /** Each machine's pool on the graphics card (by where it is), and when it was last drawn. */
    private static final Map<BlockPos, Pool> POOLS = new HashMap<>();
    private static long sweptAt;

    private static final class Pool {
        WavePool.Surface surface;
        Level level;
        int vao, vbo, ibo, edgeTex, lightTex, quads;
        float[] centres; // (each square's middle: x, z, from the machine)
        int[] cells;     // (the pool's cells drawn: x, z each)
        byte[] light;
        long[] keys;
        IntBuffer order;
        final Matrix4f sortedFor = new Matrix4f();
        boolean sorted;
        long usedAt;

        void close() {
            if (vao != 0) GlStateManager._glDeleteVertexArrays(vao);
            if (vbo != 0) GlStateManager._glDeleteBuffers(vbo);
            if (ibo != 0) GlStateManager._glDeleteBuffers(ibo);
            if (edgeTex != 0) GlStateManager._deleteTexture(edgeTex);
            if (lightTex != 0) GlStateManager._deleteTexture(lightTex);
            if (order != null) MemoryUtil.memFree(order);
            vao = vbo = ibo = edgeTex = lightTex = 0;
            order = null;
        }
    }

    private WavePoolGpu() {}

    /** Whether the same surface (its shape and edges), not just the same object. */
    private static boolean same(WavePool.Surface a, WavePool.Surface b) {
        return a == b || (a != null && b != null && a.y() == b.y() && a.minX() == b.minX() && a.minZ() == b.minZ() && a.sizeX() == b.sizeX()
                && a.sizeZ() == b.sizeZ() && java.util.Arrays.equals(a.edge(), b.edge()));
    }

    /** Draws the pool's waves on the graphics card; false (drawn on the CPU) when it can't be. */
    static boolean draw(WaveMachineBlockEntity be, Level level, WavePool.Surface s, WavePool.Waves w, Direction f, BlockPos o, double t,
                        Matrix4f m, float tr, float tg, float tb, float day) {
        ShaderInstance sh = shader;
        if (off || sh == null || com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse() || !RenderSystem.isOnRenderThread()
                || s.sizeX() * STEPS + 1 > Short.MAX_VALUE || s.sizeZ() * STEPS + 1 > Short.MAX_VALUE) {
            return false;
        }
        try {
            long now = Util.getMillis();
            if (now - sweptAt > 10_000L) { // (pools not drawn for half a minute: let go of)
                sweptAt = now;
                for (Iterator<Pool> it = POOLS.values().iterator(); it.hasNext(); ) {
                    Pool p = it.next();
                    if (now - p.usedAt > 30_000L) {
                        p.close();
                        it.remove();
                    }
                }
            }
            BlockPos key = o.immutable();
            Pool p = POOLS.get(key);
            if (p == null || p.level != level || !same(p.surface, s)) {
                if (p != null) p.close();
                p = build(s, o);
                p.level = level;
                POOLS.put(key, p);
            }
            p.usedAt = now;
            if (p.quads == 0) return true;
            float base = s.y() + 0.889F + 0.015F - o.getY();
            updateLight(p, level, s);
            sort(p, m, base);

            RenderType type = WaveMachineRenderer.Types.WATER; // (see-through, depth written, no culling: as on the CPU)
            type.setupRenderState();
            RenderSystem.setShaderTexture(0, p.edgeTex);
            RenderSystem.setShaderTexture(1, p.lightTex);
            sh.setDefaultUniforms(VertexFormat.Mode.TRIANGLES, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(),
                    Minecraft.getInstance().getWindow());
            sh.safeGetUniform("PoseMat").set(m);
            sh.safeGetUniform("GridSize").set(s.sizeX() * STEPS + 1, s.sizeZ() * STEPS + 1);
            sh.safeGetUniform("PoolSize").set(s.sizeX(), s.sizeZ());
            sh.safeGetUniform("PoolMin").set((float) (s.minX() - o.getX()), (float) (s.minZ() - o.getZ()));
            double a = Math.toRadians(w.angle());
            double fx = f.getStepX() * Math.cos(a) - f.getStepZ() * Math.sin(a), fz = f.getStepZ() * Math.cos(a) + f.getStepX() * Math.sin(a);
            sh.safeGetUniform("Way").set((float) fx, (float) fz);
            double k = 2.0 * Math.PI / w.length();
            sh.safeGetUniform("Wave").set(w.height(), w.chop(), (float) k, w.foam());
            // (the clocks turned round on the CPU, in doubles: the same angles the CPU's sines get)
            double turn = 2.0 * Math.PI;
            sh.safeGetUniform("Phase").set((float) ((t * 0.08 * w.speed() * Math.sqrt(k * 1.05)) % turn),
                    (float) ((t * 0.11 * w.speed()) % turn), (float) ((t * 0.17 * w.speed()) % turn));
            sh.safeGetUniform("Big").set(Math.max(0.02F, w.height()));
            sh.safeGetUniform("Foamy").set(w.foam() > 0.0F && w.height() >= 0.08F ? 1 : 0);
            sh.safeGetUniform("Day").set(day);
            // (the tint as the CPU packed it: each part out of 255)
            sh.safeGetUniform("Tint").set((int) (tr * 255.0F) / 255.0F, (int) (tg * 255.0F) / 255.0F, (int) (tb * 255.0F) / 255.0F);
            sh.safeGetUniform("WaveTime").set(LavaLampRenderer.seconds());
            var client = Minecraft.getInstance().level;
            float daylight = client == null ? 1.0F : (client.getSkyDarken(1.0F) - 0.2F) / 0.8F;
            sh.safeGetUniform("Daylight").set(Math.max(0.0F, Math.min(1.0F, daylight)));
            sh.apply();
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(p.vao);
            RenderSystem.drawElements(GL11.GL_TRIANGLES, p.quads * 6, GL11.GL_UNSIGNED_INT);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
            sh.clear();
            type.clearRenderState();
            if (!said) {
                said = true;
                SkyBlocksMod.LOGGER.info("Shadered+ wave pool: its waves worked out on the graphics card");
            }
            return true;
        } catch (RuntimeException e) {
            off = true;
            SkyBlocksMod.LOGGER.warn("Shadered+ wave pool: couldn't work its waves out on the graphics card; on the CPU from now on", e);
            return false;
        }
    }

    private static Pool build(WavePool.Surface s, BlockPos o) {
        Pool p = new Pool();
        p.surface = s;
        int cellCount = 0;
        for (int ci = 0; ci < s.sizeX(); ci++) {
            for (int cj = 0; cj < s.sizeZ(); cj++) {
                if (s.has(s.minX() + ci, s.minZ() + cj)) cellCount++;
            }
        }
        p.cells = new int[cellCount * 2];
        p.quads = cellCount * STEPS * STEPS;
        p.centres = new float[p.quads * 2];
        p.keys = new long[p.quads];
        p.light = new byte[s.sizeX() * s.sizeZ() * 2];
        java.util.Arrays.fill(p.light, (byte) -1); // (none yet: the first look uploads it)
        float base = s.y() + 0.889F + 0.015F - o.getY();
        int size = FORMAT.getVertexSize();
        ByteBuffer data = MemoryUtil.memAlloc(Math.max(1, p.quads * 4 * size));
        try {
            int q = 0, c = 0;
            for (int ci = 0; ci < s.sizeX(); ci++) {
                for (int cj = 0; cj < s.sizeZ(); cj++) {
                    if (!s.has(s.minX() + ci, s.minZ() + cj)) continue;
                    p.cells[c++] = ci;
                    p.cells[c++] = cj;
                    for (int a = 0; a < STEPS; a++) {
                        for (int b = 0; b < STEPS; b++) {
                            int i0 = ci * STEPS + a, j0 = cj * STEPS + b;
                            // (its four corners, wound the same way round as on the CPU)
                            int[][] corners = {{i0, j0}, {i0, j0 + 1}, {i0 + 1, j0 + 1}, {i0 + 1, j0}};
                            float cx = 0, cz = 0;
                            for (int[] k : corners) {
                                float wx = s.minX() + (float) k[0] / STEPS, wz = s.minZ() + (float) k[1] / STEPS;
                                float lx = wx - o.getX(), lz = wz - o.getZ();
                                data.putFloat(lx).putFloat(base).putFloat(lz);
                                data.putFloat(wx % 256.0F).putFloat(wz % 256.0F);
                                data.putShort((short) k[0]).putShort((short) k[1]);
                                data.putShort((short) ci).putShort((short) cj);
                                cx += lx * 0.25F;
                                cz += lz * 0.25F;
                            }
                            p.centres[q * 2] = cx;
                            p.centres[q * 2 + 1] = cz;
                            q++;
                        }
                    }
                }
            }
            data.flip();
            p.vao = GlStateManager._glGenVertexArrays();
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(p.vao);
            p.vbo = GlStateManager._glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, p.vbo);
            GlStateManager._glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STATIC_DRAW);
            FORMAT.setupBufferState();
            p.ibo = GlStateManager._glGenBuffers();
            GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, p.ibo);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
        } finally {
            MemoryUtil.memFree(data);
        }
        p.order = MemoryUtil.memAllocInt(Math.max(1, p.quads * 6));
        // how far each cell is from the edge (1 .. 4; 0 not pool), and its light (block, sky: 0 .. 15)
        p.edgeTex = texture(GL30.GL_R8, GL11.GL_RED, s.sizeX(), s.sizeZ(), s.edge());
        p.lightTex = texture(GL30.GL_RG8, GL30.GL_RG, s.sizeX(), s.sizeZ(), new byte[s.sizeX() * s.sizeZ() * 2]);
        return p;
    }

    private static int texture(int inner, int format, int w, int h, byte[] bytes) {
        int id = GlStateManager._genTexture();
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
        upload(w, h, format, bytes, inner, true);
        return id;
    }

    private static void upload(int w, int h, int format, byte[] bytes, int inner, boolean whole) {
        ByteBuffer buf = MemoryUtil.memAlloc(bytes.length);
        try {
            buf.put(bytes).flip();
            GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
            if (whole) {
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, inner, w, h, 0, format, GL11.GL_UNSIGNED_BYTE, buf);
            } else {
                GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, format, GL11.GL_UNSIGNED_BYTE, buf);
            }
            GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    /** Each cell's light as the CPU looks it up each frame; uploaded when it's changed. */
    private static void updateLight(Pool p, Level level, WavePool.Surface s) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        boolean changed = false;
        for (int c = 0; c < p.cells.length; c += 2) {
            int ci = p.cells[c], cj = p.cells[c + 1];
            int packed = LevelRenderer.getLightColor(level, at.set(s.minX() + ci, s.y() + 1, s.minZ() + cj));
            byte block = (byte) ((packed & 0xFFFF) / 16), sky = (byte) ((packed >> 16 & 0xFFFF) / 16);
            int k = (ci + cj * s.sizeX()) * 2;
            if (p.light[k] != block || p.light[k + 1] != sky) {
                p.light[k] = block;
                p.light[k + 1] = sky;
                changed = true;
            }
        }
        if (changed) {
            GlStateManager._bindTexture(p.lightTex);
            upload(s.sizeX(), s.sizeZ(), GL30.GL_RG, p.light, GL30.GL_RG8, false);
        }
    }

    /** Its squares far to near from the eye (as the game sorts see-through quads), when it's seen from somewhere new. */
    private static void sort(Pool p, Matrix4f m, float base) {
        if (p.sorted && p.sortedFor.equals(m)) return;
        p.sortedFor.set(m);
        p.sorted = true;
        Vector3f v = new Vector3f();
        for (int q = 0; q < p.quads; q++) {
            m.transformPosition(p.centres[q * 2], base, p.centres[q * 2 + 1], v);
            float d = v.lengthSquared();
            // (far first: the distance's bits, flipped so the biggest sorts first; then which square)
            p.keys[q] = ((long) (Integer.MAX_VALUE - Float.floatToIntBits(d)) << 32) | q;
        }
        java.util.Arrays.sort(p.keys);
        IntBuffer order = p.order;
        order.clear();
        for (int n = 0; n < p.quads; n++) {
            int q = (int) p.keys[n], v0 = q * 4;
            order.put(v0).put(v0 + 1).put(v0 + 2).put(v0 + 2).put(v0 + 3).put(v0);
        }
        order.flip();
        BufferUploader.invalidate();
        GlStateManager._glBindVertexArray(p.vao);
        GlStateManager._glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, p.ibo);
        GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, order, GL15.GL_STREAM_DRAW);
        GlStateManager._glBindVertexArray(0);
        BufferUploader.invalidate();
    }
}
