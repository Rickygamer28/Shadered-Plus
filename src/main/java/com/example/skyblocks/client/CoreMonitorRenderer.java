package com.example.skyblocks.client;

import com.example.skyblocks.CoreMonitorBlock;
import com.example.skyblocks.CoreMonitorBlockEntity;
import com.example.skyblocks.PowerCoreBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * A core monitor's screen, live: how full its core is (big, and a bar), its last ten minutes as a glowing curve, energy in
 * and out, how many cores its network has - or "no core", or "no signal" when its core isn't loaded.
 */
public class CoreMonitorRenderer implements BlockEntityRenderer<CoreMonitorBlockEntity> {
    /** Each core look's colour (as its screen's). */
    static final int[] ACCENT = {0xFFFF9A3C, 0xFF9A9CFF, 0xFFC070FF, 0xFF60C8FF};
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/misc/white.png");
    /** The screen's edges (the block's face, inside its bezel). */
    private static final float X0 = -0.4375F, X1 = 0.4375F, Y0 = 0.125F, Y1 = 0.875F;

    public CoreMonitorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(CoreMonitorBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()))) return; // (hidden behind walls)
        Direction facing = be.getBlockState().getValue(CoreMonitorBlock.FACING);
        pose.pushPose();
        pose.translate(0.5F - facing.getStepX() * 0.314F, 0.0F, 0.5F - facing.getStepZ() * 0.314F);
        pose.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        }));
        VertexConsumer vc = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
        PoseStack.Pose p = pose.last();
        rect(vc, p, X0, Y0, X1, Y1, 0.0F, 0xFF070A12, overlay);
        Font font = Minecraft.getInstance().font;
        int accent = ACCENT[Math.floorMod(be.skin(), ACCENT.length)];
        if (be.status() != CoreMonitorBlockEntity.LIVE) {
            boolean none = be.status() == CoreMonitorBlockEntity.NONE;
            boolean blink = (System.currentTimeMillis() / 600) % 2 == 0;
            text(font, pose, buffers, Component.translatable(none ? "screen.skyblocks.core_monitor.none_short" : "screen.skyblocks.core_monitor.no_signal_short").getString(),
                    0.0F, 0.56F, 0.009F, none ? 0xFFB8C2D2 : blink ? 0xFFFF5A5A : 0xFF7A3030, true);
            if (none) {
                text(font, pose, buffers, Component.translatable("screen.skyblocks.core_monitor.how_short").getString(), 0.0F, 0.42F, 0.0042F, 0xFF8A96AA, true);
            }
            pose.popPose();
            return;
        }
        double full = Math.min(1.0, be.energy() / (double) Math.max(1, be.capacity()));
        // (its shapes first, then its words: words in the same buffers end the shapes' batch)
        rect(vc, p, X0 + 0.04F, 0.665F, X1 - 0.04F, 0.695F, 0.001F, 0xFF1A2130, overlay);
        rect(vc, p, X0 + 0.04F, 0.665F, X0 + 0.04F + (float) ((X1 - X0 - 0.08F) * full), 0.695F, 0.002F, accent, overlay);
        // the last ten minutes
        byte[] recent = be.recent();
        float gx0 = X0 + 0.04F, gx1 = X1 - 0.04F, gy0 = 0.29F, gy1 = 0.62F;
        rect(vc, p, gx0, gy0, gx1, gy1, 0.001F, 0xFF0C1220, overlay);
        int n = recent.length;
        if (n >= 2) {
            float step = (gx1 - gx0) / (PowerCoreBlockEntity.POINTS - 1);
            float start = gx1 - (n - 1) * step;
            int fill = (accent & 0xFFFFFF) | 0x60000000;
            for (int i = 0; i < n - 1; i++) {
                float a = (recent[i] & 255) / 255.0F, b = (recent[i + 1] & 255) / 255.0F;
                float xa = start + i * step, xb = xa + step;
                float ya = gy0 + (gy1 - gy0) * a, yb = gy0 + (gy1 - gy0) * b;
                quad(vc, p, xa, gy0, xb, gy0, xb, yb, xa, ya, 0.002F, fill, overlay);
                quad(vc, p, xa, ya - 0.006F, xb, yb - 0.006F, xb, yb + 0.006F, xa, ya + 0.006F, 0.003F, accent, overlay);
            }
        }
        // how full, big; how many cores in its network; energy in and out
        text(font, pose, buffers, String.format(java.util.Locale.ROOT, full >= 0.9995 ? "100%%" : "%.1f%%", full * 100), X0 + 0.04F, 0.79F, 0.0105F, accent, false);
        if (be.netSize() > 1) {
            String net = "\u00D7" + be.netSize();
            text(font, pose, buffers, net, X1 - 0.04F - font.width(net) * 0.0055F, 0.8F, 0.0055F, 0xFFB8C2D2, false);
        }
        text(font, pose, buffers, "+" + PowerCoreBlockEntity.fe(be.rateIn()) + "/t", X0 + 0.04F, 0.2F, 0.0042F, 0xFF8FEFA0, false);
        String out = "-" + PowerCoreBlockEntity.fe(be.rateOut()) + "/t";
        text(font, pose, buffers, out, X1 - 0.04F - font.width(out) * 0.0042F, 0.2F, 0.0042F, 0xFFFF8A6A, false);
        pose.popPose();
    }

    /** Text on the screen: its left (or middle, centred) at x, its middle at y, s blocks a pixel. */
    private static void text(Font font, PoseStack pose, MultiBufferSource buffers, String s, float x, float y, float scale, int colour, boolean centred) {
        pose.pushPose();
        pose.translate(x, y, 0.004F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(s, centred ? -font.width(s) / 2.0F : 0.0F, -4.0F, colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0,
                LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void rect(VertexConsumer vc, PoseStack.Pose p, float x0, float y0, float x1, float y1, float z, int colour, int overlay) {
        quad(vc, p, x0, y0, x1, y0, x1, y1, x0, y1, z, colour, overlay);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose p, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float z,
                             int colour, int overlay) {
        v(vc, p, ax, ay, z, colour, overlay);
        v(vc, p, bx, by, z, colour, overlay);
        v(vc, p, cx, cy, z, colour, overlay);
        v(vc, p, dx, dy, z, colour, overlay);
    }

    private static void v(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, int colour, int overlay) {
        vc.addVertex(p, x, y, z).setColor(colour).setUv(0.5F, 0.5F).setOverlay(overlay).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0.0F, 0.0F, 1.0F);
    }
}
