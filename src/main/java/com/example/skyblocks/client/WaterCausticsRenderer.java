package com.example.skyblocks.client;

import com.example.skyblocks.WaterCausticsBlockEntity;
import com.example.skyblocks.island.ShaderedSkyItems;
import com.mojang.blaze3d.vertex.PoseStack;
import com.noodlegamer76.shadered.client.renderer.SkyblockRenderer;
import com.noodlegamer76.shadered.client.util.skyblock.SkyblockBatchData;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import org.joml.Matrix4f;

/** A Shadered sky under a water caustics block: its cube is queued with Shadered, exactly like a sky block's. */
public class WaterCausticsRenderer implements BlockEntityRenderer<WaterCausticsBlockEntity> {
    public WaterCausticsRenderer(BlockEntityRendererProvider.Context context) {}

    private static final net.minecraft.resources.ResourceLocation[] LIGHT = {
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/water_caustics_overlay_slow"),
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/water_caustics_overlay"),
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.example.skyblocks.SkyBlocksMod.MOD_ID, "block/water_caustics_overlay_fast")};
    /** How high the ceiling over each is (blocks up; 0 none), and when that was last looked at - by block. */
    private static final java.util.Map<Long, long[]> CEILINGS = new java.util.HashMap<>();

    /** The ceiling over it: the first block above (up to 8 up) whose underside is solid; 0 none. */
    private static int ceilingOf(WaterCausticsBlockEntity be) {
        var level = be.getLevel();
        long now = level == null ? 0L : level.getGameTime();
        long[] c = CEILINGS.get(be.getBlockPos().asLong());
        if (c != null && now - c[1] < 20 && now >= c[1]) {
            return (int) c[0];
        }
        int found = 0;
        if (level != null) {
            BlockPos.MutableBlockPos p = be.getBlockPos().mutable();
            for (int up = 1; up <= 8; up++) {
                p.move(net.minecraft.core.Direction.UP);
                var s = level.getBlockState(p);
                if (s.isFaceSturdy(level, p, net.minecraft.core.Direction.DOWN)) {
                    found = up;
                    break;
                }
            }
        }
        if (CEILINGS.size() > 512) CEILINGS.clear();
        CEILINGS.put(be.getBlockPos().asLong(), new long[] {found, now});
        return found;
    }

    /**
     * Its light thrown up onto the ceiling: the same dancing light (at its speed, in its tint) on the underside of the
     * block over it, softly fading out round its edges, fainter the further up it is.
     */
    private static void ceiling(WaterCausticsBlockEntity be, net.minecraft.world.level.block.state.BlockState state, PoseStack poseStack, MultiBufferSource buffers) {
        int up = ceilingOf(be);
        if (up <= 1) { // (right on top of it: nowhere for the light to go)
            return;
        }
        var sprite = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS)
                .apply(LIGHT[state.getValue(com.example.skyblocks.WaterCausticsBlock.SPEED)]);
        int tint = com.example.skyblocks.WaterCausticsBlock.TINTS[state.getValue(com.example.skyblocks.WaterCausticsBlock.TINT)];
        int r = tint >> 16 & 255, g = tint >> 8 & 255, b = tint & 255;
        float strength = 0.95F * (1.0F - (up - 2) / 10.0F);
        // (added on, as light is: brighter, never darker)
        var vc = buffers.getBuffer(RenderType.eyes(net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS));
        var pose = poseStack.last();
        float y = up - 0.003F, reach = 0.6F + 0.12F * up; // (spreading wider the higher it is)
        int n = 4;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                for (int k = 0; k < 4; k++) {
                    int ci = i + (k == 1 || k == 2 ? 1 : 0), cj = j + (k >= 2 ? 1 : 0);
                    float u = ci / (float) n, w = cj / (float) n;
                    float x = 0.5F + (u * 2.0F - 1.0F) * reach, z = 0.5F + (w * 2.0F - 1.0F) * reach;
                    float du = u * 2.0F - 1.0F, dw = w * 2.0F - 1.0F;
                    float fade = Math.max(0.0F, 1.0F - (du * du + dw * dw)); // (round, soft at its edge)
                    float lk = strength * fade * fade;
                    vc.addVertex(pose, x, y, z).setColor((int) (r * lk), (int) (g * lk), (int) (b * lk), 255).setUv(sprite.getU(u), sprite.getV(w))
                            .setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0.0F, -1.0F, 0.0F);
                }
            }
        }
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(WaterCausticsBlockEntity be) {
        var st = be.getBlockState();
        boolean c = st.hasProperty(com.example.skyblocks.WaterCausticsBlock.CEILING) && st.getValue(com.example.skyblocks.WaterCausticsBlock.CEILING);
        return c ? new net.minecraft.world.phys.AABB(be.getBlockPos()).expandTowards(0, 9, 0).inflate(1.7, 0, 1.7) : new net.minecraft.world.phys.AABB(be.getBlockPos());
    }

    @Override
    public void render(WaterCausticsBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        if (!EntitySightCulling.inView(getRenderBoundingBox(be))) { // (behind walls: not drawn - the box takes in its ceiling light)
            return;
        }
        net.minecraft.world.level.block.state.BlockState state = be.getBlockState();
        if (state.hasProperty(com.example.skyblocks.WaterCausticsBlock.CEILING) && state.getValue(com.example.skyblocks.WaterCausticsBlock.CEILING)) {
            ceiling(be, state, poseStack, buffers);
        }
        ShaderedSkyItems.Sky sky = be.sky();
        if (sky == null) {
            return;
        }
        SkyblockBatchData data = SkyblockRenderer.getData(sky.type());
        if (data != null) {
            data.add(sky.pass(), be.getBlockPos(), new Matrix4f(poseStack.last().pose()), false, 1.0F);
        }
    }
}
