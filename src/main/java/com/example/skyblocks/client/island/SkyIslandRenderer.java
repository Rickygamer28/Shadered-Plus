package com.example.skyblocks.client.island;

import com.example.skyblocks.island.IslandData;
import com.example.skyblocks.island.IslandPaintingBlock;
import net.minecraft.world.level.block.state.BlockState;
import com.example.skyblocks.island.SkyIslandBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.Minecraft;

/** Draws a placed Sky Island: the scanned island as a miniature floating (and gently bobbing) above its pedestal. */
public class SkyIslandRenderer implements BlockEntityRenderer<SkyIslandBlockEntity> {
    /** Marks an island that couldn't be decoded or baked (retried only if the island changes). */
    private record Broken(IslandData source) {}

    /** Mobs inside are drawn up to this many blocks away per block of their size (per block the island is shown wide). */
    private static final double FIGURE_REACH = 24.0;
    /**
     * Block entities inside (chests, signs, sky blocks...) are drawn up to this far (per block the island is shown wide):
     * a 25-block island on a 1-block pedestal shows a block 1/25 block wide, a few pixels from here on.
     */
    private static final double DETAIL_REACH = 24.0;
    /** How high above the bottom of the block the island's lowest point floats. */
    private static final float FLOAT = 0.35F;

    public SkyIslandRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(SkyIslandBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight, int packedOverlay) {
        IslandData data = be.island();
        Level level = be.getLevel();
        BlockState state = be.getBlockState();
        boolean painting = state.getBlock() instanceof IslandPaintingBlock;
        int width = 1, height = 1;
        // a painting copied into a Sky Island: its neighbours are in that island, not in the world
        IslandView host = IslandRendering.island;
        boolean copied = host != null && be.getBlockPos().getX() > IslandView.FAR / 2;
        if (painting && copied && IslandRendering.inWindow) {
            return; // (a painting inside a painting's window: its window can't be cut out inside the other one)
        }
        net.minecraft.world.level.BlockGetter around = copied ? host.copies() : level;
        if (painting && level != null) {
            if (state.getValue(IslandPaintingBlock.CCW) || state.getValue(IslandPaintingBlock.DOWN)) {
                // part of a joined painting: its bottom corner block draws the whole thing
                if (be.clientView instanceof IslandView old) {
                    old.close();
                }
                be.clientView = null;
                return;
            }
            int[] size = size(be, around, state);
            width = size[0];
            height = size[1];
        }
        if (!com.example.skyblocks.client.EntitySightCulling.inView(getRenderBoundingBox(be))) return; // (hidden behind walls)
        if (data == null || level == null) {
            if (be.clientView instanceof IslandView old) {
                old.close(); // island taken out of a painting
                be.clientView = null;
            }
            if (painting && level != null) {
                // an empty painting still shows its room
                IslandWindow.render(null, null, be.background(), be.rotation(), state.getValue(IslandPaintingBlock.FACING), width, height, poseStack, partialTick, packedLight, 0, 0, false);
            }
            return;
        }
        if (be.clientView instanceof Broken broken) {
            if (broken.source.equals(data)) {
                if (painting) {
                    IslandWindow.render(null, null, be.background(), be.rotation(), state.getValue(IslandPaintingBlock.FACING), width, height, poseStack, partialTick, packedLight, 0, 0, false);
                }
                return; // same island that failed before: don't retry every frame
            }
            be.clientView = null;
        }
        IslandView view = be.clientView instanceof IslandView v && data.equals(v.source) ? v : null;
        if (view == null) {
            if (be.clientView instanceof IslandView old) {
                old.close();
            }
            long started = System.nanoTime();
            try {
                view = IslandView.decode(data, level, be.getBlockPos());
            } catch (RuntimeException e) {
                view = null;
            }
            if (com.example.skyblocks.client.WorldTiming.force) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ render test: island decoded in {} ms", (System.nanoTime() - started) / 1.0e6);
            }
            be.clientView = view != null ? view : new Broken(data);
            if (view == null) {
                return;
            }
        }
        if (!view.meshReady() && !IslandView.mayBake()) {
            // (another island was baked this frame: this one next frame - not all at once, in one long stutter)
            if (painting) {
                IslandWindow.render(null, null, be.background(), be.rotation(), state.getValue(IslandPaintingBlock.FACING), width, height, poseStack, partialTick, packedLight, 0, 0, false);
            }
            return;
        }
        IslandMesh mesh;
        try {
            long started = System.nanoTime();
            mesh = view.mesh();
            if (com.example.skyblocks.client.WorldTiming.force && System.nanoTime() - started > 1_000_000L) {
                com.example.skyblocks.SkyBlocksMod.LOGGER.info("Shadered+ render test: island mesh built in {} ms", (System.nanoTime() - started) / 1.0e6);
            }
        } catch (RuntimeException e) {
            view.close();
            be.clientView = new Broken(data);
            return;
        }

        long time = level.getGameTime();
        // Far away the mobs and block entities inside are a pixel or two: not worth ticking or drawing them.
        // (Distances scale with how big the island is shown: a joined painting or a wide pedestal shows it bigger.)
        net.minecraft.world.phys.Vec3 viewer = IslandRendering.viewer != null ? IslandRendering.viewer
                : Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double distance = Math.sqrt(viewer.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(be.getBlockPos())));
        double shown = painting ? Math.min(width, height) : Math.max(1.0, be.displayWidth());
        // in a mirror: just the island's blocks (the real view ticks and draws the rest)
        boolean simple = IslandRendering.inMirror;
        double figureReach = simple ? 0.0 : FIGURE_REACH * shown;
        boolean details = !simple && distance < DETAIL_REACH * shown;
        // A pedestal's mobs live in its block entity (they can walk over to Sky Islands next to it); a painting's
        // figures are the scanned ones.
        java.util.List<com.example.skyblocks.island.IslandMob> mobs = painting ? null : be.mobs();
        if (!simple && (painting ? distance < figureReach * view.biggestFigure()
                : distance < figureReach * view.biggestPedestalFigure(mobs))) {
            if (painting) {
                view.tickTo(time);
            } else {
                view.tickPedestal(time, mobs);
            }
        }

        if (painting) {
            IslandWindow.render(view, mesh, be.background(), be.rotation(), state.getValue(IslandPaintingBlock.FACING), width, height, poseStack, partialTick, packedLight,
                    distance, figureReach, details);
            if (be.name() != null && !simple) {
                IslandPlaque.renderOnPainting(be.name(), state.getValue(IslandPaintingBlock.FRAME), state.getValue(IslandPaintingBlock.FACING), width, poseStack, buffer, packedLight);
            }
            return;
        }
        poseStack.pushPose();
        // Same block size for every island (like the painting): a 25-wide island fills the pedestal.
        float scale = be.displayWidth() / (float) com.example.skyblocks.island.IslandScan.MAX_SIZE;
        float bob = Mth.sin(((time % 24000L) + partialTick) * 0.05F) * 0.04F;
        poseStack.translate(0.5F, FLOAT + bob, 0.5F);
        poseStack.scale(scale, scale, scale);
        poseStack.translate(-view.contentCenterX(), -view.lowestLayer(), -view.contentCenterZ());
        mesh.render(poseStack.last(), buffer);
        if (!simple) {
            // infinity mirrors and cubes inside: drawn with their own shaders after the block entities
            com.example.skyblocks.client.InfinityMirrorRenderer.queueIsland(view.infinity(), poseStack.last().pose());
            // aquariums and dance floors too
            com.example.skyblocks.client.AquariumRenderer.queueIsland(view.aquariums(), poseStack.last().pose());
            com.example.skyblocks.client.DanceFloorRenderer.queueIsland(view.danceFloors(), poseStack.last().pose());
            // portals given a Shadered sky: that sky
            com.example.skyblocks.client.PortalSkyRenderer.drawInIsland(view, view.portalSkies, poseStack, buffer, true);
        }
        // With a shader pack, cats drawn with Shadered's own shader into Iris's buffers don't show: collect them and
        // draw them through our own target (client/iris/IrisIslandTarget); in Iris's shadow pass they are skipped.
        boolean irisCats = details && (com.example.skyblocks.client.iris.IrisIslandTarget.active()
                || com.example.skyblocks.client.iris.IrisIslandTarget.shadowPass());
        if (details) {
            boolean wasCollecting = IslandRendering.collectCats; // (a mirror collects them too)
            IslandRendering.collectCats = irisCats || wasCollecting;
            try {
                view.renderBlockEntities(poseStack, buffer, partialTick);
            } finally {
                IslandRendering.collectCats = wasCollecting;
            }
            if (irisCats) {
                com.example.skyblocks.client.iris.IrisIslandTarget.queueCats(); // drawn with all the others later
            }
        }
        if (!simple) {
            view.renderPedestal(mobs, poseStack, buffer, partialTick, distance, figureReach);
        }
        poseStack.popPose();
        // its name floats above it while you look at it
        if (be.name() != null && !simple && Minecraft.getInstance().hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(be.getBlockPos())) {
            float top = FLOAT + bob + (view.highestLayer() - view.lowestLayer() + 1) * scale;
            IslandPlaque.renderAbovePedestal(be.name(), top, poseStack, buffer, packedLight);
        }
    }

    /** A painting's size as joined (wide, high), and when it was worked out - again only as blocks change (or now and then). */
    private static final class Size {
        final int[] wh = new int[2];
        long changes = -1, at;
    }

    private static final java.util.Map<SkyIslandBlockEntity, Size> SIZES = new java.util.WeakHashMap<>();

    /** How wide and high a painting is, joined with those round it (found by walking along them: kept, in the world). */
    private static int[] size(SkyIslandBlockEntity be, net.minecraft.world.level.BlockGetter around, BlockState state) {
        BlockPos pos = be.getBlockPos();
        if (around != be.getLevel() || be.getLevel() == null) { // (a painting copied into an island: as it is there)
            return new int[] {IslandPaintingBlock.width(around, pos, state), IslandPaintingBlock.height(around, pos, state)};
        }
        Size s = SIZES.computeIfAbsent(be, k -> new Size());
        long changes = com.example.skyblocks.client.MirrorRenderer.worldChanges(), now = be.getLevel().getGameTime();
        if (s.changes != changes || now - s.at > 40 || now < s.at) {
            s.wh[0] = IslandPaintingBlock.width(around, pos, state);
            s.wh[1] = IslandPaintingBlock.height(around, pos, state);
            s.changes = changes;
            s.at = now;
        }
        return s.wh;
    }

    @Override
    public AABB getRenderBoundingBox(SkyIslandBlockEntity be) {
        BlockPos pos = be.getBlockPos();
        BlockState state = be.getBlockState();
        if (state.getBlock() instanceof IslandPaintingBlock && be.getLevel() != null) {
            // a joined painting spans width x height blocks; the room goes into the wall behind it
            int[] size = size(be, be.getLevel(), state);
            int w = size[0], h = size[1];
            BlockPos far = pos.relative(state.getValue(IslandPaintingBlock.FACING).getClockWise(), w - 1).above(h - 1);
            return new AABB(pos).minmax(new AABB(far)).inflate(Math.max(w, h) + 1.0);
        }
        IslandData data = be.island();
        double half = be.displayWidth() / 2.0 + 0.5;
        double top = FLOAT + 1.0 + (data != null && data.size() > 0 ? be.displayWidth() * (double) data.height() / data.size() : 1.0);
        return new AABB(pos.getX() + 0.5 - half, pos.getY(), pos.getZ() + 0.5 - half,
                pos.getX() + 0.5 + half, pos.getY() + top, pos.getZ() + 0.5 + half);
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
