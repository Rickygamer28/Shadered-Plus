package com.example.skyblocks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** A burned record in the hand, the inventory, a frame: the record itself, its cover printed on its label. */
public class RecordItemRenderer extends BlockEntityWithoutLevelRenderer {
    public RecordItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext ctx, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        RecordDraw.record(buffers, pose.last(), stack, 0.5F, 0.5F, 0.47F, 0.5F, 0.03F, light, overlay);
    }
}
