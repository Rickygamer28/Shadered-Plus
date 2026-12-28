package com.example.skyblocks.client.island;

import com.example.skyblocks.island.IslandScan;
import com.example.skyblocks.island.IslandScannerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * When the scanner's Area button is on: outlines the area it will scan (white) and the ground layer, where the
 * floating-island underside starts (green). While its menu is open, the outline follows the menu's values.
 */
public class IslandScannerRenderer implements BlockEntityRenderer<IslandScannerBlockEntity> {

    public IslandScannerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(IslandScannerBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, int packedOverlay) {
        int size, above, depth;
        boolean showArea;
        if (Minecraft.getInstance().screen instanceof IslandScannerScreen screen && screen.pos().equals(be.getBlockPos())) {
            size = screen.size();
            above = screen.above();
            depth = screen.depth();
            showArea = screen.showArea();
        } else {
            size = be.size();
            above = be.above();
            depth = be.depth();
            showArea = be.showArea();
        }
        boolean screenOpen = Minecraft.getInstance().screen instanceof IslandScannerScreen sc && sc.pos().equals(be.getBlockPos());
        if (!screenOpen && !com.example.skyblocks.client.EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        renderPreview(be, partialTick, poseStack, buffer, size, above, depth);
        sweep(be, partialTick, poseStack, buffer);
        if (!showArea) {
            return;
        }
        int r = size / 2;
        VertexConsumer lines = buffer.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(poseStack, lines, -r, -1 - depth, -r, r + 1, above, r + 1,
                1.0F, 1.0F, 1.0F, 1.0F);
        LevelRenderer.renderLineBox(poseStack, lines, -r, -1, -r, r + 1, 0, r + 1, 0.4F, 1.0F, 0.5F, 1.0F);
    }

    /** How long a scan's sweep takes to rise through its area (ticks). */
    private static final float SWEEP = 36.0F;

    /**
     * Just scanned: a sheet of pale light sweeping up through the area it copied, bottom to top, its edges brighter, a
     * glow trailing under it - fading in at the bottom and out at the top.
     */
    private static void sweep(IslandScannerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        if (be.getLevel() == null) {
            return;
        }
        float t = (be.getLevel().getGameTime() - be.sweepAt + partialTick) / SWEEP;
        if (t < 0.0F || t > 1.0F || be.sweepSize <= 0) {
            return;
        }
        int r = be.sweepSize / 2;
        float x0 = -r, x1 = r + 1, z0 = -r, z1 = r + 1, bottom = -1 - be.sweepDepth, top = be.sweepAbove;
        float y = Mth.lerp(t * t * (3 - 2 * t), bottom, top);
        float a = Mth.clamp(Math.min(t * 6.0F, (1.0F - t) * 4.0F), 0.0F, 1.0F);
        VertexConsumer v = buffers.getBuffer(RenderType.lightning());
        org.joml.Matrix4f m = pose.last().pose();
        float r0 = 0.55F, g0 = 0.95F, b0 = 1.0F;
        // the sheet (both faces), faint in the middle
        sheet(v, m, x0, z0, x1, z1, y, r0, g0, b0, 0.18F * a);
        // its edges, bright: a thin band round it
        float e = 0.06F;
        band(v, m, x0, z0, x1, z0, y, e, r0, g0, b0, 0.85F * a);
        band(v, m, x1, z0, x1, z1, y, e, r0, g0, b0, 0.85F * a);
        band(v, m, x1, z1, x0, z1, y, e, r0, g0, b0, 0.85F * a);
        band(v, m, x0, z1, x0, z0, y, e, r0, g0, b0, 0.85F * a);
        // a glow trailing under it, up the sides of the area
        float trail = Math.min(1.5F, y - bottom);
        wall(v, m, x0, z0, x1, z0, y - trail, y, r0, g0, b0, 0.35F * a);
        wall(v, m, x1, z0, x1, z1, y - trail, y, r0, g0, b0, 0.35F * a);
        wall(v, m, x1, z1, x0, z1, y - trail, y, r0, g0, b0, 0.35F * a);
        wall(v, m, x0, z1, x0, z0, y - trail, y, r0, g0, b0, 0.35F * a);
    }

    private static void sheet(VertexConsumer v, org.joml.Matrix4f m, float x0, float z0, float x1, float z1, float y, float r, float g, float b, float a) {
        v.addVertex(m, x0, y, z0).setColor(r, g, b, a);
        v.addVertex(m, x0, y, z1).setColor(r, g, b, a);
        v.addVertex(m, x1, y, z1).setColor(r, g, b, a);
        v.addVertex(m, x1, y, z0).setColor(r, g, b, a);
        v.addVertex(m, x1, y, z0).setColor(r, g, b, a);
        v.addVertex(m, x1, y, z1).setColor(r, g, b, a);
        v.addVertex(m, x0, y, z1).setColor(r, g, b, a);
        v.addVertex(m, x0, y, z0).setColor(r, g, b, a);
    }

    /** A thin upright band along one edge of the sheet, from (ax, az) to (bx, bz), e high round y (both faces). */
    private static void band(VertexConsumer v, org.joml.Matrix4f m, float ax, float az, float bx, float bz, float y, float e, float r, float g, float b, float a) {
        wall(v, m, ax, az, bx, bz, y - e, y + e, r, g, b, a);
    }

    /** An upright quad from (ax, az) to (bx, bz), y0 .. y1: clear at the bottom, as given at the top (both faces). */
    private static void wall(VertexConsumer v, org.joml.Matrix4f m, float ax, float az, float bx, float bz, float y0, float y1, float r, float g, float b, float a) {
        v.addVertex(m, ax, y0, az).setColor(r, g, b, 0.0F);
        v.addVertex(m, bx, y0, bz).setColor(r, g, b, 0.0F);
        v.addVertex(m, bx, y1, bz).setColor(r, g, b, a);
        v.addVertex(m, ax, y1, az).setColor(r, g, b, a);
        v.addVertex(m, ax, y1, az).setColor(r, g, b, a);
        v.addVertex(m, bx, y1, bz).setColor(r, g, b, a);
        v.addVertex(m, bx, y0, bz).setColor(r, g, b, 0.0F);
        v.addVertex(m, ax, y0, az).setColor(r, g, b, 0.0F);
    }

    /** How often the area is checked for changes (ticks); the preview is rebuilt only when something changed. */
    private static final int PREVIEW_REFRESH = 20;
    /** The preview's block entities (chests, sky blocks, cats...) are drawn up to this far away. */
    private static final double PREVIEW_DETAIL = 10.0;
    /** The preview is this many blocks wide, floating above the lens. */
    private static final float PREVIEW_WIDTH = 0.9F;

    /** The live preview of the island floating above the scanner's lens, slowly turning. */
    private static void renderPreview(IslandScannerBlockEntity be, float partialTick, PoseStack poseStack,
                                      MultiBufferSource buffer, int size, int above, int depth) {
        Level level = be.getLevel();
        Minecraft mc = Minecraft.getInstance();
        if (level == null || mc.player == null
                || mc.player.distanceToSqr(be.getBlockPos().getCenter()) > 48 * 48) {
            return;
        }
        long time = level.getGameTime();
        int key = (size * 31 + above) * 31 + depth;
        IslandView view = be.clientPreview instanceof IslandView v ? v : null;
        boolean due = time - be.previewTime >= PREVIEW_REFRESH || time < be.previewTime;
        if (view != null && key == be.previewKey && due) {
            // time to look again: only rebuild if a block in the area actually changed
            long hash = IslandView.previewHash(level, be.getBlockPos(), size, above, depth);
            if (hash == be.previewHash) {
                be.previewTime = time;
                due = false;
            }
        }
        if (view == null || key != be.previewKey || due) {
            try {
                be.previewHash = IslandView.previewHash(level, be.getBlockPos(), size, above, depth);
                view = IslandView.preview(level, be.getBlockPos(), size, above, depth);
            } catch (RuntimeException e) {
                return; // keep the old one, if any, until the next try
            }
            if (be.clientPreview instanceof IslandView old) {
                old.close(); // frees its blocks on the graphics card
            }
            be.clientPreview = view;
            be.previewKey = key;
            be.previewTime = time;
        }
        IslandMesh mesh;
        try {
            mesh = view.mesh();
        } catch (RuntimeException e) {
            return;
        }
        // Same block size for every area (like the painting): the largest area (25 wide) fills the preview width.
        float scale = PREVIEW_WIDTH / IslandScan.MAX_SIZE;
        float spin = ((time % 3600L) + partialTick) * 0.5F;
        float bob = Mth.sin(((time % 24000L) + partialTick) * 0.06F) * 0.03F;
        poseStack.pushPose();
        poseStack.translate(0.5F, 1.12F + bob, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-view.contentCenterX(), -view.lowestLayer(), -view.contentCenterZ());
        mesh.render(poseStack.last(), buffer);
        // (in a mirror, or more than a few blocks off - the preview's blocks are a few pixels each: just the blocks)
        if (!IslandRendering.inMirror && mc.player.distanceToSqr(be.getBlockPos().getCenter()) < PREVIEW_DETAIL * PREVIEW_DETAIL) {
            view.renderBlockEntities(poseStack, buffer, partialTick);
        }
        poseStack.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(IslandScannerBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(13, 26, 13);
    }

    @Override
    public boolean shouldRenderOffScreen(IslandScannerBlockEntity be) {
        return true;
    }
}
