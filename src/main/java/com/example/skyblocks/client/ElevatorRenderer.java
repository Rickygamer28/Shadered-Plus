package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * An elevator (ElevatorBaseBlockEntity), drawn by its base: its cabin, wherever it is up the shaft, in its look - traced
 * through a box round it by shaders/core/elevator_cabin (a glass capsule, a hard-light platform, a bubble pod, a warp
 * cabin, a crystal cabin, a cloud) - with its floor buttons inside (ElevatorButtons) and its floor's number over it (an
 * arrow while it moves); and the shaft itself, by
 * shaders/core/elevator_shaft: for the bubble pod, the warp cabin and the cloud, its walls (the solid blocks round it)
 * turned to glowing water, deep space (stars streaking past as it moves), or open sky; the glass capsule's rings of
 * energy up the shaft; the crystal cabin's rail. Each part drawn right away, in order (as the time crystal's), after the
 * coloured lights (LatePass). The base draws it all: the cabin is seen anywhere up the shaft (shouldRenderOffScreen),
 * and with a shader pack goes over the pack's image as the base does (iris/IrisDefer).
 */
public class ElevatorRenderer implements BlockEntityRenderer<ElevatorBaseBlockEntity> {
    static ShaderInstance cabinShader, shaftShader, buttonShader;
    /** The box round the cabin: from its floor's top, its middle; and its half-size. */
    private static final float MID = 0.8F, HX = 1.5F, HY = 2.0F;
    /** How tall its cabin's drawn, at its scale of 1 (its roof's top over its floor). */
    static final float ROOF = 2.73F;
    private static final int[] LIGHT = {0x7CCBFF, 0x7CFFCF, 0xE7A0FF, 0xB09CFF, 0xC88CFF, 0xFFF0C8};
    /** Which looks turn the shaft's walls: the bubble pod (water), the warp cabin (space), the cloud (sky). */
    private static boolean walls(int skin) {
        return skin == 2 || skin == 3 || skin == 5;
    }

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator_cabin"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    s -> cabinShader = s);
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator_shaft"), DefaultVertexFormat.POSITION_TEX_COLOR,
                    s -> shaftShader = s);
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "elevator_button"), DefaultVertexFormat.POSITION_COLOR,
                    s -> buttonShader = s);
        }
    }

    abstract static class Types extends RenderType {
        static final RenderType CABIN = create("skyblocks_elevator_cabin", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> cabinShader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        static final RenderType WALL = create("skyblocks_elevator_wall", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shaftShader))
                        .setTransparencyState(NO_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));
        static final RenderType GLOW = create("skyblocks_elevator_glow", DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS, 65536, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shaftShader))
                        .setTransparencyState(ADDITIVE_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        /** The floor buttons inside the cabin (ElevatorButtons): flat colour. */
        static final RenderType BUTTONS = create("skyblocks_elevator_buttons", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
                CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> buttonShader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types() {
            super("", DefaultVertexFormat.POSITION, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }
    }

    public ElevatorRenderer(BlockEntityRendererProvider.Context context) {}

    /** Its cabin (found again now and then). */
    private static ElevatorCabinEntity cabin(ElevatorBaseBlockEntity be) {
        Level level = be.getLevel();
        ElevatorCabinEntity c = be.clientCabin;
        if ((c == null || c.isRemoved()) && level != null && level.getGameTime() % 10 == 0) {
            List<ElevatorCabinEntity> l = level.getEntitiesOfClass(ElevatorCabinEntity.class, be.shaft(), e -> e.base().equals(be.getBlockPos()));
            be.clientCabin = c = l.isEmpty() ? null : l.get(0);
        }
        return c != null && !c.isRemoved() ? c : null;
    }

    /** The shaft's walls: each solid block round it facing in, up its height (found again every couple of seconds). */
    private static int[] walls(ElevatorBaseBlockEntity be) {
        Level level = be.getLevel();
        if (level == null) {
            return new int[0];
        }
        if (level.getGameTime() - be.clientWallsAt < 40 && level.getGameTime() >= be.clientWallsAt) {
            return be.clientWalls;
        }
        be.clientWallsAt = level.getGameTime();
        BlockPos b = be.getBlockPos();
        int top = be.top() - b.getY();
        it.unimi.dsi.fastutil.ints.IntArrayList out = new it.unimi.dsi.fastutil.ints.IntArrayList();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // side 0 north, 1 south, 2 west, 3 east (the blocks one out from the shaft's edge); t: along it, 0 .. width - 1
        int w = be.width(), x0 = be.x0(), z0 = be.z0();
        for (int y = 1; y <= top; y++) {
            for (int side = 0; side < 4; side++) {
                for (int t = 0; t < w; t++) {
                    int x = side < 2 ? x0 + t : (side == 2 ? x0 - 1 : x0 + w), z = side < 2 ? (side == 0 ? z0 - 1 : z0 + w) : z0 + t;
                    p.set(x, b.getY() + y, z);
                    BlockState s = level.getBlockState(p);
                    if (s.isSolidRender(level, p)) {
                        out.add(side);
                        out.add(t);
                        out.add(y);
                    }
                }
            }
        }
        be.clientWalls = out.toIntArray();
        return be.clientWalls;
    }

    // ---- drawn even when the game leaves its base out ----

    /** The elevators loaded here (their bases). */
    private static final java.util.Set<ElevatorBaseBlockEntity> LOADED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private static long frame;

    public static void loaded(ElevatorBaseBlockEntity be) {
        LOADED.add(be);
    }

    /**
     * An elevator whose base the game didn't draw this frame - its base out of sight, or in a part of the world it
     * skipped (as some performance mods do) - while its shaft is in sight: drawn now. (Its cabin, up the shaft, stood
     * still - not drawn moving - till you looked at its base.)
     */
    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
    public static final class Always {
        private Always() {}

        @net.neoforged.bus.api.SubscribeEvent
        public static void onStage(net.neoforged.neoforge.client.event.RenderLevelStageEvent event) {
            if (MirrorRenderer.isRenderingReflection()) {
                return;
            }
            if (event.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) {
                frame++;
                return;
            }
            if (event.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
                return;
            }
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null || LOADED.isEmpty()) {
                return;
            }
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
            boolean drew = false;
            for (ElevatorBaseBlockEntity be : new java.util.ArrayList<>(LOADED)) {
                if (be.isRemoved() || be.getLevel() != mc.level) {
                    LOADED.remove(be);
                    continue;
                }
                if (be.clientDrawnFrame == frame || !event.getFrustum().isVisible(be.shaft())) {
                    continue;
                }
                net.minecraft.core.BlockPos at = be.getBlockPos();
                net.minecraft.world.phys.Vec3 cam = event.getCamera().getPosition();
                PoseStack pose = event.getPoseStack();
                pose.pushPose();
                pose.translate(at.getX() - cam.x, at.getY() - cam.y, at.getZ() - cam.z);
                mc.getBlockEntityRenderDispatcher().render(be, pt, pose, buffers);
                pose.popPose();
                drew = true;
            }
            if (drew) {
                buffers.endLastBatch();
            }
        }
    }

    @Override
    public void render(ElevatorBaseBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (cabinShader == null || shaftShader == null || buttonShader == null) {
            return;
        }
        if (!MirrorRenderer.isRenderingReflection()) {
            be.clientDrawnFrame = frame;
        }
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        ElevatorCabinEntity cabin = cabin(be);
        BlockPos b = be.getBlockPos();
        float shown = cabin != null ? cabin.shownLanding(partialTick) : be.floors()[0];
        float landing = shown - b.getY();
        float vel = cabin != null ? cabin.velocity(partialTick - 1.0F) : 0.0F;
        boolean moving = cabin != null && cabin.moving();
        int skin = be.skin();
        int top = be.top() - b.getY();
        Matrix4f m = new Matrix4f(pose.last().pose());
        // (the shaft's middle and half its width, from the base's corner; its cabin's height)
        float cx = (float) (be.centreX() - b.getX()), cz = (float) (be.centreZ() - b.getZ()), half = be.width() / 2.0F;
        int tall = be.cabinHeight();
        int lx0 = be.x0() - b.getX(), lz0 = be.z0() - b.getZ(), wide = be.width();
        ShaderLightRenderer.add(pose, cx, landing + 1.2F, cz, 3.0F + half * 2.0F, LIGHT[skin]);
        int[] walls = walls(skin) ? walls(be) : new int[0];
        int floor = be.floorAt(shown) + 1;
        int target = cabin != null ? be.floorAt(cabin.target()) + 1 : floor;
        Runnable draw = () -> {
            // (the call panels' displays first: the shaft's walls of light keep their depth, and would hide them from inside)
            panelDisplays(m, be, floor - 1, target - 1, moving, skin);
            if (walls.length > 0) {
                drawNow(Types.WALL, vc -> walls(vc, m, walls, skin, landing, vel, lx0, lz0, wide));
            }
            if (skin == 0) {
                drawNow(Types.GLOW, vc -> rings(vc, m, top, landing, vel, cx, cz, half));
            } else if (skin == 4) {
                int side = ElevatorButtons.side(be);
                drawNow(Types.GLOW, vc -> rail(vc, m, top, vel, side, cx, cz, half));
            }
            // (the buttons before the cabin: its glass laid over them, seen from outside)
            ElevatorButtons.draw(m, be, landing, landing + b.getY(), floor - 1, target - 1, moving, com.example.skyblocks.client.ElevatorScreen.ACCENT[skin] & 0xFFFFFF,
                    partialTick);
            drawNow(Types.CABIN, vc -> cabinBox(vc, m, landing, skin, vel, cx, cz, wide, tall));
            label(m, cx, cz, landing + tall + 0.05F, moving ? (vel > 0 ? "▲ " : "▼ ") + target : String.valueOf(floor), skin);
        };
        if (!LatePass.later(src -> draw.run())) {
            draw.run();
        }
    }

    static void drawNow(RenderType type, java.util.function.Consumer<VertexConsumer> emit) {
        com.mojang.blaze3d.vertex.BufferBuilder builder = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(type.mode(), type.format());
        emit.accept(builder);
        com.mojang.blaze3d.vertex.MeshData mesh = builder.build();
        if (mesh != null) {
            type.draw(mesh);
        }
    }

    /** How fast it's going, for the shaders (128: still; 40 a block a tick). */
    private static int velByte(float vel) {
        return Mth.clamp(Math.round(128 + vel * 40.0F), 0, 255);
    }

    /** The box round the cabin: its faces turned away from the eye (from inside it: all of them). */
    private static void cabinBox(VertexConsumer vc, Matrix4f m, float landing, int skin, float vel, float cx, float cz, int wide, int tall) {
        // (its box, scaled to its width and height: drawn for 3 across, its roof's top 2.73 over its floor - scaled so that's its height)
        float hx = HX * wide / 3.0F, hy = HY * tall / ROOF, cy = landing + MID * tall / ROOF;
        Vector3f centre = m.transformPosition(cx, cy, cz, new Vector3f());
        float ex = -centre.x, ey = -centre.y, ez = -centre.z;
        int[][] faces = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};
        float[] towards = {-ex - hx, ex - hx, -ey - hy, ey - hy, -ez - hx, ez - hx};
        for (int f = 0; f < 6; f++) {
            if (towards[f] > 0) {
                continue;
            }
            for (int c : faces[f]) {
                float x = ((c & 1) * 2 - 1) * hx, y = (((c >> 1) & 1) * 2 - 1) * hy, z = (((c >> 2) & 1) * 2 - 1) * hx;
                vc.addVertex(m, cx + x, cy + y, cz + z).setColor(skin, wide, tall, 255).setUv(c, vel);
            }
        }
    }

    /** The walls: a sheet just in front of each solid block's face round the shaft. */
    private static void walls(VertexConsumer vc, Matrix4f m, int[] walls, int skin, float landing, float vel, int lx0, int lz0, int wide) {
        int vb = velByte(vel);
        float e = 0.004F;
        // (the shaft's sides, from the base's corner: north z, south z, west x, east x)
        float nz = lz0 + e, sz = lz0 + wide - e, wx = lx0 + e, ex = lx0 + wide - e;
        // (each look's pattern slides by as the cabin goes: how far, for so far up)
        float slide = skin == 3 ? landing * 1.6F : skin == 5 ? landing * 0.5F : landing * 0.25F;
        for (int i = 0; i + 2 < walls.length; i += 3) {
            int side = walls[i], t = walls[i + 1], y = walls[i + 2];
            float y0 = y, y1 = y + 1;
            float u0 = t + side * 7.0F, u1 = t + 1 + side * 7.0F; // (each wall its own part of the pattern)
            float v0 = y0 - slide, v1 = y1 - slide;
            float ax0 = lx0 + t, ax1 = lx0 + t + 1, az0 = lz0 + t, az1 = lz0 + t + 1;
            switch (side) {
                case 0 -> quad(vc, m, ax0, y0, nz, ax1, y0, nz, ax1, y1, nz, ax0, y1, nz, u0, u1, v0, v1, skin, 0, vb);
                case 1 -> quad(vc, m, ax0, y0, sz, ax1, y0, sz, ax1, y1, sz, ax0, y1, sz, u0, u1, v0, v1, skin, 0, vb);
                case 2 -> quad(vc, m, wx, y0, az0, wx, y0, az1, wx, y1, az1, wx, y1, az0, u0, u1, v0, v1, skin, 0, vb);
                default -> quad(vc, m, ex, y0, az0, ex, y0, az1, ex, y1, az1, ex, y1, az0, u0, u1, v0, v1, skin, 0, vb);
            }
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2,
                             float x3, float y3, float z3, float u0, float u1, float v0, float v1, int skin, int mode, int vb) {
        vc.addVertex(m, x0, y0, z0).setColor(skin, mode, vb, 255).setUv(u0, v0);
        vc.addVertex(m, x1, y1, z1).setColor(skin, mode, vb, 255).setUv(u1, v0);
        vc.addVertex(m, x2, y2, z2).setColor(skin, mode, vb, 255).setUv(u1, v1);
        vc.addVertex(m, x3, y3, z3).setColor(skin, mode, vb, 255).setUv(u0, v1);
    }

    /** The glass capsule's rings of energy, every two blocks up the shaft: brighter near the cabin, and as it speeds. */
    private static void rings(VertexConsumer vc, Matrix4f m, int top, float landing, float vel, float cx, float cz, float half) {
        int vb = velByte(vel);
        for (int y = 2; y <= top; y += 2) {
            float d = Math.abs(y - (landing + 1.2F));
            int near = Mth.clamp(Math.round(255 - d * 18.0F), 40, 255);
            float s = half, yy = y + 0.01F;
            vc.addVertex(m, cx - s, yy, cz - s).setColor(0, 1, vb, near).setUv(-1, -1);
            vc.addVertex(m, cx - s, yy, cz + s).setColor(0, 1, vb, near).setUv(-1, 1);
            vc.addVertex(m, cx + s, yy, cz + s).setColor(0, 1, vb, near).setUv(1, 1);
            vc.addVertex(m, cx + s, yy, cz - s).setColor(0, 1, vb, near).setUv(1, -1);
        }
    }

    /** The crystal cabin's rail: a strip of crystal up the middle of one side of the shaft (its buttons' side). */
    private static void rail(VertexConsumer vc, Matrix4f m, int top, float vel, int side, float mx, float mz, float half) {
        int vb = velByte(vel);
        net.minecraft.world.phys.Vec3 n = ElevatorButtons.normal(side), r = ElevatorButtons.right(side);
        float out = half - 0.02F, w = 0.2F;
        float cx = mx - (float) n.x * out, cz = mz - (float) n.z * out;
        float x0 = cx - (float) r.x * w, z0 = cz - (float) r.z * w, x1 = cx + (float) r.x * w, z1 = cz + (float) r.z * w;
        vc.addVertex(m, x0, 0.0F, z0).setColor(4, 2, vb, 255).setUv(-1, 0);
        vc.addVertex(m, x1, 0.0F, z1).setColor(4, 2, vb, 255).setUv(1, 0);
        vc.addVertex(m, x1, top + 1, z1).setColor(4, 2, vb, 255).setUv(1, top + 1);
        vc.addVertex(m, x0, top + 1, z0).setColor(4, 2, vb, 255).setUv(-1, top + 1);
    }

    /** The floor it's at (or going to, with an arrow) over the cabin, turned to face you. */
    private static void label(Matrix4f m, float x, float z, float y, String text, int skin) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        PoseStack ps = new PoseStack();
        ps.last().pose().set(m);
        ps.translate(x, y, z);
        ps.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        ps.scale(0.035F, -0.035F, 0.035F);
        MultiBufferSource.BufferSource src = DrawNow.now(null);
        int colour = com.example.skyblocks.client.ElevatorScreen.ACCENT[skin];
        font.drawInBatch(text, -font.width(text) / 2.0F, 0, colour, false, ps.last().pose(), src, Font.DisplayMode.NORMAL, 0x40000000,
                LightTexture.FULL_BRIGHT);
        src.endBatch();
    }

    /**
     * Over each call panel, a little display as in a real lift: the floor the cabin's at (or going to, with an arrow),
     * and under it the panel's own floor's name (red if it's private and you can't stop there).
     */
    private static void panelDisplays(Matrix4f m, ElevatorBaseBlockEntity be, int at, int target, boolean moving, int skin) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || be.panels().length == 0) {
            return;
        }
        net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        BlockPos b = be.getBlockPos();
        int accent = com.example.skyblocks.client.ElevatorScreen.ACCENT[skin];
        int ar = (accent >> 16) & 255, ag = (accent >> 8) & 255, ab = accent & 255;
        String big = (moving ? (target > at ? "\u25B2 " : "\u25BC ") : "") + ((moving ? target : at) + 1);
        Font font = mc.font;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long l : be.panels()) {
            p.set(l);
            if (cam.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) > 40 * 40) {
                continue;
            }
            net.minecraft.world.level.block.state.BlockState state = mc.level.getBlockState(p);
            if (!(state.getBlock() instanceof com.example.skyblocks.ElevatorPanelBlock)) {
                continue;
            }
            net.minecraft.core.Direction facing = state.getValue(com.example.skyblocks.ElevatorPanelBlock.FACING);
            int floor = be.floorAt(com.example.skyblocks.ElevatorPanelBlock.landing(mc.level, p));
            boolean locked = mc.player != null && !be.mayUse(mc.player, floor);
            String name = be.name(floor);
            String small = name.isEmpty() ? net.minecraft.network.chat.Component.translatable("message.skyblocks.elevator.floor", floor + 1).getString() : name;
            // (on the panel's face, just over it: its plate's front is 2/16 out from the block's back)
            PoseStack ps = new PoseStack();
            ps.last().pose().set(m);
            ps.translate(p.getX() - b.getX() + 0.5F - facing.getStepX() * 0.372F, p.getY() - b.getY(), p.getZ() - b.getZ() + 0.5F - facing.getStepZ() * 0.372F);
            ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(switch (facing) {
                case NORTH -> 180.0F;
                case EAST -> 90.0F;
                case WEST -> -90.0F;
                default -> 0.0F;
            }));
            Matrix4f d = new Matrix4f(ps.last().pose());
            float w = 0.27F, y0 = 0.84F, y1 = 1.13F;
            drawNow(Types.BUTTONS, vc -> {
                plate(vc, d, -w - 0.012F, y0 - 0.012F, w + 0.012F, y1 + 0.012F, 0.0F, ar, ag, ab, 230);
                plate(vc, d, -w, y0, w, y1, 0.002F, 10, 12, 20, 245);
            });
            MultiBufferSource.BufferSource src = DrawNow.now(null);
            ps.pushPose();
            ps.translate(0.0F, 1.03F, 0.005F);
            ps.scale(0.0135F, -0.0135F, 0.0135F);
            font.drawInBatch(big, -font.width(big) / 2.0F, -4.0F, 0xFF000000 | accent, false, ps.last().pose(), src, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
            ps.popPose();
            ps.translate(0.0F, 0.9F, 0.005F);
            float s = Math.min(0.0068F, (2 * w - 0.04F) / Math.max(1, font.width(small)));
            ps.scale(s, -s, s);
            font.drawInBatch(small, -font.width(small) / 2.0F, -4.0F, locked ? 0xFFE05050 : 0xFFE8E8F0, false, ps.last().pose(), src, Font.DisplayMode.NORMAL, 0,
                    LightTexture.FULL_BRIGHT);
            src.endBatch();
        }
    }


    /** A flat rectangle (x0, y0 to x1, y1) facing +z, out by z. */
    private static void plate(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float z, int r, int g, int b, int a) {
        vc.addVertex(m, x0, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x1, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x1, y1, z).setColor(r, g, b, a);
        vc.addVertex(m, x0, y1, z).setColor(r, g, b, a);
    }

    @Override
    public boolean shouldRenderOffScreen(ElevatorBaseBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(ElevatorBaseBlockEntity be) {
        return be.shaft().inflate(4.0); // (its call panels' displays too)
    }
}
