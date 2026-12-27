package com.example.skyblocks.client;

import com.example.skyblocks.SkyHolderBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noodlegamer76.shadered.client.util.SkyblockType;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The Sky Beacon: a glowing core of its sky in a glass case, and from it a beam of the sky straight up into the
 * heavens (stopped, like a beacon's, by a solid block), turning slowly in a soft glow.
 */
public class SkyBeaconRenderer implements BlockEntityRenderer<SkyHolderBlockEntity> {
    private final float[] quads = new float[(6 + 4) * 40];
    // (kept from frame to frame, filled again for each beacon drawn)
    private static final float[] P0 = new float[3], P1 = new float[3], P2 = new float[3], P3 = new float[3];
    private static final float[][] CUBE = new float[8][3];
    private static final int[][] SIDES = {{0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}, {0, 4, 6, 2}, {1, 3, 7, 5}};
    private static final float[][] CORNERS = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
    private static final Vector3f V = new Vector3f();

    public SkyBeaconRenderer(BlockEntityRendererProvider.Context context) {}

    /** How high the beam goes (blocks above the beacon), looked at again every two seconds. */
    private static int beamHeight(SkyHolderBlockEntity be, Level level) {
        long now = level.getGameTime();
        if (be.beamTop == Integer.MIN_VALUE || now - be.beamChecked > 40 || now < be.beamChecked) {
            BlockPos pos = be.getBlockPos();
            int top = level.getMaxBuildHeight();
            BlockPos.MutableBlockPos p = pos.mutable();
            for (int y = pos.getY() + 1; y < level.getMaxBuildHeight(); y++) {
                p.setY(y);
                var state = level.getBlockState(p);
                if (!state.isAir() && state.isSolidRender(level, p)) {
                    top = y;
                    break;
                }
            }
            be.beamTop = top;
            be.beamChecked = now;
        }
        return be.beamTop - be.getBlockPos().getY() - 1;
    }

    @Override
    public void render(SkyHolderBlockEntity be, float partialTick, PoseStack ps, MultiBufferSource buffers, int light, int overlay) {
        Level level = be.getLevel();
        if (level == null || !EntitySightCulling.inView(getRenderBoundingBox(be))) { // (none of it to be seen: behind walls)
            return;
        }
        SkyblockType type = be.sky();
        float t = (level.getGameTime() % 240000L) + partialTick;
        int height = beamHeight(be, level);
        ps.pushPose();
        ps.translate(0.5F, 0.0F, 0.5F);
        int n = 0;
        // ---- the core: a cube of the sky, turning ----
        ps.pushPose();
        ps.translate(0.0F, 0.5F + 2.0F / 16.0F, 0.0F);
        ps.mulPose(Axis.YP.rotationDegrees(t * 1.2F));
        n = box(quads, n, ps.last().pose(), 0.21F);
        ps.popPose();
        // ---- the beam: a slowly turning square column of the sky ----
        float r = 0.2F;
        if (height > 0) {
            ps.pushPose();
            ps.mulPose(Axis.YP.rotationDegrees(t * 0.8F));
            Matrix4f m = ps.last().pose();
            float y0 = 1.0F, y1 = 1.0F + height;
            for (int i = 0; i < 4; i++) {
                float[] a = CORNERS[i], b = CORNERS[(i + 1) % 4];
                n = SkyQuads.quad(quads, n, at(m, a[0] * r, y0, a[1] * r, P0), at(m, a[0] * r, y1, a[1] * r, P1), at(m, b[0] * r, y1, b[1] * r, P2),
                        at(m, b[0] * r, y0, b[1] * r, P3));
            }
            ps.popPose();
        }
        if (type != null) {
            SkyQuads.draw(type, quads, n, buffers);
        }
        // ---- its glow: two fainter columns round it, and a halo where it leaves the beacon ----
        if (height > 0) {
            VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
            float y1 = 1.0F + height;
            for (int layer = 0; layer < 2; layer++) {
                ps.pushPose();
                ps.mulPose(Axis.YP.rotationDegrees(-t * (0.5F + layer * 0.4F) + layer * 45.0F));
                Matrix4f m = ps.last().pose();
                float rr = r + 0.05F + layer * 0.07F;
                int alpha = layer == 0 ? 14 : 7;
                for (int i = 0; i < 4; i++) {
                    float[] a = CORNERS[i], b = CORNERS[(i + 1) % 4];
                    for (int pass = 0; pass < 2; pass++) {
                        float[] p = pass == 0 ? a : b, q = pass == 0 ? b : a;
                        put(glow, m, p[0] * rr, 1.0F, p[1] * rr, alpha);
                        put(glow, m, p[0] * rr, y1, p[1] * rr, alpha / 3);
                        put(glow, m, q[0] * rr, y1, q[1] * rr, alpha / 3);
                        put(glow, m, q[0] * rr, 1.0F, q[1] * rr, alpha);
                    }
                }
                ps.popPose();
            }
            Matrix4f m = ps.last().pose();
            float pulse = 0.5F + 0.12F * Mth.sin(t * 0.1F);
            for (int i = 0; i < 12; i++) {
                float a0 = i * Mth.TWO_PI / 12, a1 = (i + 1) * Mth.TWO_PI / 12;
                for (int pass = 0; pass < 2; pass++) {
                    float p = pass == 0 ? a0 : a1, q = pass == 0 ? a1 : a0;
                    glow.addVertex(m, 0.0F, 1.01F, 0.0F).setColor(255, 255, 255, 90);
                    glow.addVertex(m, Mth.cos(p) * pulse, 1.01F, Mth.sin(p) * pulse).setColor(200, 190, 255, 0);
                    glow.addVertex(m, Mth.cos(q) * pulse, 1.01F, Mth.sin(q) * pulse).setColor(200, 190, 255, 0);
                    glow.addVertex(m, 0.0F, 1.01F, 0.0F).setColor(255, 255, 255, 90);
                }
            }
        }
        ps.popPose();
    }

    /** A cube (half-size h, about the pose's origin), sky-filled. */
    private static int box(float[] out, int n, Matrix4f m, float h) {
        float[][] v = CUBE;
        for (int i = 0; i < 8; i++) {
            at(m, (i & 1) == 0 ? -h : h, (i & 2) == 0 ? -h : h, (i & 4) == 0 ? -h : h, v[i]);
        }
        for (int[] s : SIDES) {
            n = SkyQuads.quad(out, n, v[s[0]], v[s[1]], v[s[2]], v[s[3]]);
        }
        return n;
    }

    private static void put(VertexConsumer c, Matrix4f m, float x, float y, float z, int a) {
        c.addVertex(m, x, y, z).setColor(225, 220, 255, a);
    }

    private static float[] at(Matrix4f m, float x, float y, float z, float[] into) {
        Vector3f v = m.transformPosition(x, y, z, V);
        into[0] = v.x;
        into[1] = v.y;
        into[2] = v.z;
        return into;
    }

    @Override
    public boolean shouldRenderOffScreen(SkyHolderBlockEntity be) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(SkyHolderBlockEntity be) {
        // (all of it: the case, the beam up to where it stops, and its glow round it - so it's skipped when none of that
        // is on screen, rather than drawn wherever you look)
        BlockPos p = be.getBlockPos();
        int height = be.getLevel() == null ? 0 : Math.max(0, beamHeight(be, be.getLevel()));
        return new net.minecraft.world.phys.AABB(p.getX() - 0.25, p.getY(), p.getZ() - 0.25, p.getX() + 1.25, p.getY() + 1.1 + height, p.getZ() + 1.25);
    }
}
