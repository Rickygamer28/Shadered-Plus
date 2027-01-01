package com.example.skyblocks.client;

import com.example.skyblocks.BonsaiBlockEntity;
import com.example.skyblocks.BonsaiTrees;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix4f;

/**
 * A bonsai's natural style: the sapling's real tree (as the server grew it, BonsaiTrees.grow), drawn by Minecraft's own
 * block renderer from its real blocks - any mod's, with their own colours - made once into quads, then shrunk into the
 * pot each frame.
 */
final class BonsaiNatural {
    /** The quads of each layer (8 ints a vertex: position, colour, texture, light, normal) and the tree's size. */
    private final Map<RenderType, int[]> layers = new LinkedHashMap<>();
    final int version;
    float minX, maxX, minZ, maxZ, height;
    /** Where a bird can perch: the tops of its highest blocks, spread out (its own units, as drawn: x, y, z each). */
    float[][] perches = new float[0][];

    private BonsaiNatural(int version) {
        this.version = version;
    }

    private static final Map<BonsaiBlockEntity, BonsaiNatural> BUILT = new WeakHashMap<>(), SHAPED = new WeakHashMap<>();

    static BonsaiNatural of(BonsaiBlockEntity be) {
        BonsaiNatural n = BUILT.get(be);
        if (n == null || n.version != be.naturalVersion) {
            n = build(be.natural, be, be.naturalVersion);
            BUILT.put(be, n);
        }
        return n;
    }

    /** One of the shaped styles, built of the tree's own blocks (key: which shape, of which blocks). */
    static BonsaiNatural shaped(BonsaiBlockEntity be, int key, java.util.function.Supplier<Map<BlockPos, BlockState>> blocks) {
        BonsaiNatural n = SHAPED.get(be);
        if (n == null || n.version != key) {
            n = build(blocks.get(), be, key);
            SHAPED.put(be, n);
        }
        return n;
    }

    private static BonsaiNatural build(Map<BlockPos, BlockState> blocks, BonsaiBlockEntity be, int version) {
        BonsaiNatural mesh = new BonsaiNatural(version);
        if (blocks == null || blocks.isEmpty() || be.getLevel() == null) {
            return mesh;
        }
        mesh.minX = mesh.minZ = Float.MAX_VALUE;
        mesh.maxX = mesh.maxZ = -Float.MAX_VALUE;
        for (BlockPos p : blocks.keySet()) {
            mesh.minX = Math.min(mesh.minX, p.getX());
            mesh.maxX = Math.max(mesh.maxX, p.getX() + 1);
            mesh.minZ = Math.min(mesh.minZ, p.getZ());
            mesh.maxZ = Math.max(mesh.maxZ, p.getZ() + 1);
            mesh.height = Math.max(mesh.height, p.getY() + 1 - BonsaiTrees.GROUND);
        }
        // perches: blocks with open air over them, the highest first, not too close together
        java.util.List<BlockPos> tops = new java.util.ArrayList<>();
        for (BlockPos p : blocks.keySet()) if (!blocks.containsKey(p.above())) tops.add(p);
        tops.sort((a, b) -> b.getY() != a.getY() ? b.getY() - a.getY() : Long.compare(a.asLong(), b.asLong()));
        java.util.List<float[]> picked = new java.util.ArrayList<>();
        for (BlockPos p : tops) {
            boolean apart = true;
            for (float[] q : picked) if (Math.abs(q[0] - (p.getX() + 0.5F)) + Math.abs(q[2] - (p.getZ() + 0.5F)) < 2.5F) apart = false;
            if (apart) picked.add(new float[] {p.getX() + 0.5F, p.getY() + 1 - BonsaiTrees.GROUND, p.getZ() + 0.5F});
            if (picked.size() >= 6) break;
        }
        mesh.perches = picked.toArray(new float[0][]);
        View view = new View(blocks, be.getLevel(), be.getBlockPos());
        BlockRenderDispatcher dispatcher = Minecraft.getInstance().getBlockRenderer();
        RandomSource random = RandomSource.create();
        Map<RenderType, Collector> collectors = new LinkedHashMap<>();
        PoseStack pose = new PoseStack();
        for (Map.Entry<BlockPos, BlockState> e : blocks.entrySet()) {
            BlockPos pos = e.getKey();
            BlockState state = e.getValue();
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            try {
                BakedModel model = dispatcher.getBlockModel(state);
                long seed = state.getSeed(pos);
                random.setSeed(seed);
                for (RenderType type : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                    Collector c = collectors.computeIfAbsent(type, t -> new Collector());
                    int mark = c.size;
                    pose.pushPose();
                    try {
                        pose.translate(pos.getX(), pos.getY() - BonsaiTrees.GROUND, pos.getZ());
                        random.setSeed(seed);
                        dispatcher.renderBatched(state, pos, view, pose, c, true, random, ModelData.EMPTY, type);
                    } catch (RuntimeException ex) {
                        c.size = mark; // (a block that needs a real world: left out)
                    } finally {
                        pose.popPose();
                    }
                }
            } catch (RuntimeException ignored) {
                // (left out)
            }
        }
        collectors.forEach((type, c) -> {
            if (c.size > 0) {
                mesh.layers.put(type, java.util.Arrays.copyOf(c.data, c.size));
            }
        });
        return mesh;
    }

    /** Draws it with this pose (the tree's ground-level block 0, 0, 0 at the pose's origin), at this light. */
    void render(PoseStack.Pose pose, MultiBufferSource buffers, int light) {
        boolean gpu = buffers == net.minecraft.client.Minecraft.getInstance().renderBuffers().bufferSource() // (the world itself, not an outline or a capture)
                && !com.example.skyblocks.client.iris.IrisCompat.shaderPackInUse();
        if (gpu) {
            if (uploadedLight != light) upload(light);
            drawUploaded(pose);
        }
        for (Map.Entry<RenderType, int[]> e : layers.entrySet()) {
            if (gpu && uploaded.containsKey(e.getKey())) continue; // (on the graphics card, drawn above)
            RenderType type = e.getKey() == RenderType.translucent() ? RenderType.translucentMovingBlock() : e.getKey();
            emit(e.getValue(), pose, buffers.getBuffer(type), light);
        }
    }

    private static void emit(int[] d, PoseStack.Pose pose, VertexConsumer vc, int light) {
        Matrix4f m = pose.pose();
        for (int i = 0; i < d.length; i += Collector.INTS) {
            int normal = d[i + 7];
            vc.addVertex(m, Float.intBitsToFloat(d[i]), Float.intBitsToFloat(d[i + 1]), Float.intBitsToFloat(d[i + 2])).setColor(d[i + 3])
                    .setUv(Float.intBitsToFloat(d[i + 4]), Float.intBitsToFloat(d[i + 5])).setLight(light)
                    .setNormal(pose, (byte) normal / 127.0F, (byte) (normal >> 8) / 127.0F, (byte) (normal >> 16) / 127.0F);
        }
    }

    /**
     * Its solid and cutout layers on the graphics card: uploaded once (again only if its light changes), then just drawn -
     * no per-frame work for the CPU. Translucent ones are still sent each frame, to be sorted with the world.
     */
    private final Map<RenderType, com.mojang.blaze3d.vertex.VertexBuffer> uploaded = new LinkedHashMap<>();
    private int uploadedLight = Integer.MIN_VALUE;
    /** (frees its graphics card memory once it's gone - the render thread's job) */
    private static final java.lang.ref.Cleaner CLEANER = java.lang.ref.Cleaner.create();
    private final java.util.List<com.mojang.blaze3d.vertex.VertexBuffer> owned = new java.util.concurrent.CopyOnWriteArrayList<>();
    private boolean cleaning;

    private void upload(int light) {
        uploadedLight = light;
        free(owned, new java.util.ArrayList<>(uploaded.values()));
        uploaded.clear();
        if (!cleaning) {
            cleaning = true;
            java.util.List<com.mojang.blaze3d.vertex.VertexBuffer> list = owned;
            CLEANER.register(this, () -> free(list, new java.util.ArrayList<>(list)));
        }
        for (Map.Entry<RenderType, int[]> e : layers.entrySet()) {
            RenderType type = e.getKey();
            if (type == RenderType.translucent() || type == RenderType.tripwire()) continue;
            int[] d = e.getValue();
            try (com.mojang.blaze3d.vertex.ByteBufferBuilder bytes =
                         new com.mojang.blaze3d.vertex.ByteBufferBuilder(d.length / Collector.INTS * type.format().getVertexSize() + 64)) {
                com.mojang.blaze3d.vertex.BufferBuilder builder = new com.mojang.blaze3d.vertex.BufferBuilder(bytes, type.mode(), type.format());
                emit(d, new PoseStack().last(), builder, light);
                com.mojang.blaze3d.vertex.MeshData data = builder.build();
                if (data == null) continue;
                com.mojang.blaze3d.vertex.VertexBuffer vb = new com.mojang.blaze3d.vertex.VertexBuffer(com.mojang.blaze3d.vertex.VertexBuffer.Usage.STATIC);
                vb.bind();
                vb.upload(data);
                com.mojang.blaze3d.vertex.VertexBuffer.unbind();
                uploaded.put(type, vb);
                owned.add(vb);
            } catch (RuntimeException ex) {
                // (this layer sent each frame instead)
            }
        }
    }

    private static void free(java.util.List<com.mojang.blaze3d.vertex.VertexBuffer> owned, java.util.List<com.mojang.blaze3d.vertex.VertexBuffer> list) {
        if (list.isEmpty()) return;
        owned.removeAll(list);
        com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(() -> list.forEach(com.mojang.blaze3d.vertex.VertexBuffer::close));
    }

    private void drawUploaded(PoseStack.Pose pose) {
        if (uploaded.isEmpty()) return;
        Matrix4f modelView = new Matrix4f(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix()).mul(pose.pose());
        Matrix4f projection = com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix();
        for (Map.Entry<RenderType, com.mojang.blaze3d.vertex.VertexBuffer> e : uploaded.entrySet()) {
            RenderType type = e.getKey();
            type.setupRenderState();
            try {
                net.minecraft.client.renderer.ShaderInstance shader = com.mojang.blaze3d.systems.RenderSystem.getShader();
                if (shader != null) {
                    e.getValue().bind();
                    e.getValue().drawWithShader(modelView, projection, shader);
                    com.mojang.blaze3d.vertex.VertexBuffer.unbind();
                }
            } finally {
                type.clearRenderState();
            }
        }
    }

    boolean empty() {
        return layers.isEmpty();
    }

    /** The tree's blocks, as a world to draw them from: tinted as at the pot (its biome), lit by the sky. */
    private static final class View implements BlockAndTintGetter {
        private final Map<BlockPos, BlockState> blocks;
        private final Level level;
        private final BlockPos pot;

        View(Map<BlockPos, BlockState> blocks, Level level, BlockPos pot) {
            this.blocks = blocks;
            this.level = level;
            this.pot = pot;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public int getHeight() {
            return 512;
        }

        @Override
        public int getMinBuildHeight() {
            return -128;
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            if (!shade) {
                return 1.0F;
            }
            return switch (direction) {
                case DOWN -> 0.5F;
                case UP -> 1.0F;
                case NORTH, SOUTH -> 0.8F;
                case WEST, EAST -> 0.6F;
            };
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return layer == LightLayer.SKY ? 15 : 0;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int amount) {
            return Math.max(0, 15 - amount);
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pot, resolver);
        }
    }

    /** Records the block renderer's vertices. */
    private static final class Collector implements VertexConsumer {
        static final int INTS = 8;
        int[] data = new int[INTS * 1024];
        int size;
        private int current = -1;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            if (size + INTS > data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            current = size;
            size += INTS;
            data[current] = Float.floatToRawIntBits(x);
            data[current + 1] = Float.floatToRawIntBits(y);
            data[current + 2] = Float.floatToRawIntBits(z);
            data[current + 3] = 0xFFFFFFFF;
            data[current + 4] = 0;
            data[current + 5] = 0;
            data[current + 6] = 0x00F000F0;
            data[current + 7] = pack(0, 1, 0);
            return this;
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            if (current >= 0) data[current + 3] = (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (current >= 0) {
                data[current + 4] = Float.floatToRawIntBits(u);
                data[current + 5] = Float.floatToRawIntBits(v);
            }
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            if (current >= 0) data[current + 6] = (u & 0xFFFF) | (v & 0xFFFF) << 16;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            if (current >= 0) data[current + 7] = pack(x, y, z);
            return this;
        }

        private static int pack(float x, float y, float z) {
            return (((int) (x * 127.0F)) & 0xFF) | (((int) (y * 127.0F)) & 0xFF) << 8 | (((int) (z * 127.0F)) & 0xFF) << 16;
        }
    }
}
