package com.example.skyblocks.client;

import com.example.skyblocks.ProjectorScreenBlock;
import com.example.skyblocks.ProjectorScreenBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A projector screen's screen (drawn by the first of its row): white, black-edged, rolled down from its case as far as
 * it is (ProjectorScreenBlockEntity.roll) with a weighted bar along its bottom - down when a projector's picture falls on
 * the wall under it, up again two seconds after it stops. Where a picture goes on it: fit.
 */
public class ProjectorScreenRenderer implements BlockEntityRenderer<ProjectorScreenBlockEntity> {
    /** Its screen's top (in its block), how far in front of the wall, its margin either side (blocks). */
    static final float TOP = 12.5F / 16, Z = 13.5F / 16, MARGIN = 0.06F;
    private static final ResourceLocation CLOTH = ResourceLocation.fromNamespaceAndPath("skyblocks", "block/projector_screen_cloth"),
            CASE = ResourceLocation.fromNamespaceAndPath("skyblocks", "block/projector_screen_case");

    public ProjectorScreenRenderer(BlockEntityRendererProvider.Context context) {}

    /** Its black edges: either side and at the bottom, and the deeper band at the top (blocks, for a screen this wide). */
    static float border(int w) {
        return 0.05F + 0.012F * w;
    }

    static float topBand(int w) {
        return 0.12F + 0.03F * w;
    }

    @Override
    public void render(ProjectorScreenBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        BlockState st = be.getBlockState();
        if (level == null || !(st.getBlock() instanceof ProjectorScreenBlock)) return;
        Direction facing = st.getValue(ProjectorScreenBlock.FACING);
        BlockPos pos = be.getBlockPos();
        if (!ProjectorScreenBlock.isAnchor(level, pos, facing)) return;
        int w = ProjectorScreenBlock.width(level, pos, facing);
        float drop = ProjectorScreenBlock.drop(w);
        // (down while a picture falls under it - up two seconds after it's gone; two seconds to roll all the way)
        long now = System.nanoTime();
        float dt = be.movedAt == 0 ? 0 : Math.min(0.25F, (now - be.movedAt) / 1.0e9F);
        be.movedAt = now;
        float want = level.getGameTime() - be.wantedAt < 40 ? 1 : 0;
        be.roll = want > be.roll ? Math.min(want, be.roll + dt * 0.5F) : Math.max(want, be.roll - dt * 0.5F);
        if (GroupSevenTest.screenDown(pos)) be.roll = 1; // (the render test: down, as it would be)
        float roll = be.roll * be.roll * (3 - 2 * be.roll); // (easing in and out)
        if (!EntitySightCulling.inView(box(pos, facing, w, drop))) return;

        pose.pushPose();
        pose.translate(0.5F, 0.0F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-(facing.toYRot() + 180.0F))); // (as the model's turned: its front to the north)
        pose.translate(-0.5F, 0.0F, -0.5F);
        PoseStack.Pose m = pose.last();
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        TextureAtlasSprite cloth = atlas.getSprite(CLOTH), metal = atlas.getSprite(CASE);
        VertexConsumer v = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
        // (in this frame: the row from x = 1 at its left, as you look at it, to 1 - w; the screen hanging from TOP)
        float x0 = 1 - MARGIN, x1 = 1 - w + MARGIN, down = drop * roll, bottom = TOP - down;
        int lit = net.minecraft.client.renderer.LevelRenderer.getLightColor(level, pos.relative(facing));
        if (down > 0.01F) {
            quad(v, m, cloth, x0, bottom, x1, TOP, Z, 0, 0, 1, Math.min(1, down / 3), 0xFFFFFFFF, lit, overlay, -1);
            quad(v, m, cloth, x1, bottom, x0, TOP, Z + 0.001F, 0, 0, 1, 1, 0xFFE8E8E8, lit, overlay, 1); // (its back)
            // its black edges (what's there of them, rolled down this far)
            float b = border(w), t = topBand(w);
            VertexConsumer e = buffers.getBuffer(RenderType.entityCutoutNoCull(TextureAtlas.LOCATION_BLOCKS));
            float ez = Z - 0.0015F;
            quad(e, m, metal, x0, Math.max(bottom, TOP - t), x1, TOP, ez, 0, 0, 1, 1, 0xFF0A0A0C, lit, overlay, -1);
            quad(e, m, metal, x0, bottom, x0 - b, TOP, ez, 0, 0, 1, 1, 0xFF0A0A0C, lit, overlay, -1);
            quad(e, m, metal, x1 + b, bottom, x1, TOP, ez, 0, 0, 1, 1, 0xFF0A0A0C, lit, overlay, -1);
            if (down > t) quad(e, m, metal, x0, bottom, x1, Math.min(TOP - t, bottom + b), ez, 0, 0, 1, 1, 0xFF0A0A0C, lit, overlay, -1);
        }
        // the weighted bar along its bottom (tucked under the case when rolled up)
        box(v, m, metal, x1 - 0.02F, bottom - 0.05F, Z - 0.035F, x0 + 0.02F, bottom, Z + 0.035F, lit, overlay);
        pose.popPose();
    }

    private static AABB box(BlockPos pos, Direction facing, int w, float drop) {
        BlockPos end = pos.relative(ProjectorScreenBlock.right(facing), w - 1);
        return new AABB(pos).minmax(new AABB(end)).expandTowards(0, -Math.ceil(drop), 0).inflate(0.1);
    }

    /** A flat quad from (xa, ya) to (xb, yb) at z, facing -z (side -1) or +z (1): the sprite's u0..u1, v0..v1 parts. */
    private static void quad(VertexConsumer v, PoseStack.Pose m, TextureAtlasSprite s, float xa, float ya, float xb, float yb, float z,
                             float u0, float v0, float u1, float v1, int colour, int light, int overlay, int side) {
        float ua = s.getU(u0), ub = s.getU(u1), va = s.getV(v0), vb = s.getV(v1);
        v.addVertex(m, xa, ya, z).setColor(colour).setUv(ua, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, 0, side);
        v.addVertex(m, xb, ya, z).setColor(colour).setUv(ub, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, 0, side);
        v.addVertex(m, xb, yb, z).setColor(colour).setUv(ub, va).setOverlay(overlay).setLight(light).setNormal(m, 0, 0, side);
        v.addVertex(m, xa, yb, z).setColor(colour).setUv(ua, va).setOverlay(overlay).setLight(light).setNormal(m, 0, 0, side);
    }

    private static void box(VertexConsumer v, PoseStack.Pose m, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1, int light, int overlay) {
        int c = 0xFF505358;
        quad(v, m, s, x1, y0, x0, y1, z0, 0, 0, 1, 0.2F, c, light, overlay, -1); // (front, -z)
        quad(v, m, s, x0, y0, x1, y1, z1, 0, 0, 1, 0.2F, c, light, overlay, 1);
        // (top and bottom)
        float ua = s.getU0(), ub = s.getU1(), va = s.getV0(), vb = s.getV(0.2F);
        v.addVertex(m, x0, y1, z0).setColor(c).setUv(ua, va).setOverlay(overlay).setLight(light).setNormal(m, 0, 1, 0);
        v.addVertex(m, x0, y1, z1).setColor(c).setUv(ua, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, 1, 0);
        v.addVertex(m, x1, y1, z1).setColor(c).setUv(ub, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, 1, 0);
        v.addVertex(m, x1, y1, z0).setColor(c).setUv(ub, va).setOverlay(overlay).setLight(light).setNormal(m, 0, 1, 0);
        v.addVertex(m, x1, y0, z0).setColor(c).setUv(ub, va).setOverlay(overlay).setLight(light).setNormal(m, 0, -1, 0);
        v.addVertex(m, x1, y0, z1).setColor(c).setUv(ub, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, -1, 0);
        v.addVertex(m, x0, y0, z1).setColor(c).setUv(ua, vb).setOverlay(overlay).setLight(light).setNormal(m, 0, -1, 0);
        v.addVertex(m, x0, y0, z0).setColor(c).setUv(ua, va).setOverlay(overlay).setLight(light).setNormal(m, 0, -1, 0);
    }

    /** Where a picture goes on a screen (world: its middle, its size), in front of the screen's face. */
    public record Fit(Vec3 centre, float w, float h) {}

    /**
     * A projector facing this way, its picture landing here on a wall (and this wide to tall): if that's on the wall
     * under a projector screen facing it, the screen is wanted down - and once it's all the way down, where the picture
     * goes on it (fitted inside its black edges). Otherwise null.
     */
    @Nullable
    public static Fit fit(Level level, Vec3 hit, Direction projector, float aspect) {
        Direction facing = projector.getOpposite();
        synchronized (ProjectorScreenBlockEntity.CLIENT_SCREENS) {
            for (BlockPos p : ProjectorScreenBlockEntity.CLIENT_SCREENS) {
                if (Math.abs(p.getX() + 0.5 - hit.x) > ProjectorScreenBlock.MAX_W + 1 || Math.abs(p.getZ() + 0.5 - hit.z) > ProjectorScreenBlock.MAX_W + 1
                        || hit.y > p.getY() + 1 || hit.y < p.getY() - 10) continue;
                BlockState st = level.getBlockState(p);
                if (!(st.getBlock() instanceof ProjectorScreenBlock) || st.getValue(ProjectorScreenBlock.FACING) != facing
                        || !ProjectorScreenBlock.isAnchor(level, p, facing) || !(level.getBlockEntity(p) instanceof ProjectorScreenBlockEntity be)) continue;
                int w = ProjectorScreenBlock.width(level, p, facing);
                float drop = ProjectorScreenBlock.drop(w);
                Direction right = ProjectorScreenBlock.right(facing);
                // (the wall's face behind it; along it from the row's left edge; up and down)
                Vec3 wall = p.getCenter().add(facing.getStepX() * -0.5, 0, facing.getStepZ() * -0.5);
                double away = (hit.x - wall.x) * facing.getStepX() + (hit.z - wall.z) * facing.getStepZ();
                double along = (hit.x - wall.x) * right.getStepX() + (hit.z - wall.z) * right.getStepZ() + 0.5;
                double top = p.getY() + TOP;
                if (Math.abs(away) > 0.1 || along < 0 || along > w || hit.y > top || hit.y < top - drop - 1.5) continue;
                be.wantedAt = level.getGameTime();
                if (be.roll < 0.999F) return null;
                // (inside its edges, fitted to the picture's shape)
                float b = border(w), t = topBand(w);
                float aw = w - 2 * MARGIN - 2 * b, ah = drop - t - b;
                float pw = Math.min(aw, ah * aspect), ph = pw / aspect;
                double mid = (w - 2 * MARGIN) / 2.0 + MARGIN - 0.5;
                double out = 1 - Z + 0.003; // (just in front of the screen's face)
                Vec3 c = wall.add(right.getStepX() * mid + facing.getStepX() * out, 0, right.getStepZ() * mid + facing.getStepZ() * out);
                return new Fit(new Vec3(c.x, top - t - ah / 2.0, c.z), pw, ph);
            }
        }
        return null;
    }
}
