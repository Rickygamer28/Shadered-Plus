package com.example.skyblocks.client;

import com.example.skyblocks.ChairSeatEntity;
import com.example.skyblocks.GamingChairBlock;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * A gaming chair's seat while someone sits in it: its seat and back (the chair's block shows only its base then),
 * swivelled round to face the way they look - easing round after them, as a chair does.
 */
public class ChairSeatRenderer extends EntityRenderer<ChairSeatEntity> {
    public static final ModelResourceLocation[] TOPS = new ModelResourceLocation[4];

    static {
        String[] names = {"crimson", "cobalt", "frost", "toxic"};
        for (int i = 0; i < 4; i++) {
            TOPS[i] = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "block/gaming_chair_top_" + names[i]));
        }
    }

    /** Each seat's turn now (degrees, as a body's yaw) and when last turned (ns). */
    private static final java.util.Map<ChairSeatEntity, double[]> TURNS = new java.util.WeakHashMap<>();

    public ChairSeatRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(ChairSeatEntity seat, Frustum frustum, double x, double y, double z) {
        return frustum.isVisible(new AABB(seat.chair()).expandTowards(0, 0.8, 0));
    }

    @Override
    public void render(ChairSeatEntity seat, float yaw, float pt, PoseStack pose, MultiBufferSource buffers, int light) {
        BlockPos chair = seat.chair();
        BlockState st = seat.level().getBlockState(chair);
        Entity rider = seat.getFirstPassenger();
        if (!(st.getBlock() instanceof GamingChairBlock) || !st.getValue(GamingChairBlock.OCCUPIED)) return;
        // (where they look, the seat easing round after them; nobody in it now: as it was left)
        double[] turn = TURNS.get(seat);
        long now = System.nanoTime();
        double want = rider != null ? Mth.rotLerp(pt, rider.yRotO, rider.getYRot()) : st.getValue(GamingChairBlock.FACING).toYRot();
        if (turn == null) TURNS.put(seat, turn = new double[] {want, now});
        double dt = Math.min(0.25, Math.max(0, (now - turn[1]) / 1.0e9));
        turn[0] += Mth.wrapDegrees(want - turn[0]) * (1 - Math.exp(-dt * 12));
        turn[1] = now;
        pose.pushPose();
        pose.translate(0, -ChairSeatEntity.SEAT_Y, 0); // (the chair's block's floor, under its middle)
        pose.mulPose(Axis.YP.rotationDegrees((float) (180.0 - turn[0]))); // (its front - north, as its model is - turned to face that way)
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), st,
                Minecraft.getInstance().getModelManager().getModel(TOPS[st.getValue(GamingChairBlock.COLOUR)]), 1.0F, 1.0F, 1.0F, light,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, RenderType.cutout());
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ChairSeatEntity seat) {
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
    }
}
