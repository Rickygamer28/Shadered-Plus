package com.example.skyblocks.client;

import com.example.skyblocks.MusicBoxBlock;
import com.example.skyblocks.MusicBoxBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The music box's moving parts: its lid swinging open while it plays (and shut again), the little dancer rising out
 * of it and turning on her toes, and its key turning in its side.
 */
public class MusicBoxRenderer implements BlockEntityRenderer<MusicBoxBlockEntity> {
    public static final ModelResourceLocation LID = model("block/music_box_lid"), DANCER = model("block/music_box_dancer"),
            KEY = model("block/music_box_key"), BIRD = model("block/music_box_bird"), WING_L = model("block/music_box_bird_wing_l"),
            WING_R = model("block/music_box_bird_wing_r"), CRYSTAL = model("block/music_box_crystal"), FLOWER = model("block/music_box_flower"),
            PETAL = model("block/music_box_petal");
    /** (Its figures' models, for registering.) */
    public static final ModelResourceLocation[] FIGURES = {BIRD, WING_L, WING_R, CRYSTAL, FLOWER, PETAL};

    private static ModelResourceLocation model(String path) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, path));
    }

    public MusicBoxRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(MusicBoxBlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof MusicBoxBlock) || be.getLevel() == null
                || !EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.2))) {
            return; // (or hidden behind walls)
        }
        boolean playing = state.getValue(MusicBoxBlock.PLAYING);
        // (the lid eased open and shut: by the time gone since the last frame)
        long now = System.nanoTime();
        float dt = be.animLast == 0L ? 0.0F : Math.min((now - be.animLast) / 1.0e9F, 0.1F); // (each box its own: not one timer for all)
        be.animLast = now;
        be.open += ((playing ? 1.0F : 0.0F) - be.open) * Math.min(1.0F, dt * (playing ? 3.5F : 5.0F));
        float open = be.open < 0.002F ? 0.0F : be.open;
        float ease = open * open * (3.0F - 2.0F * open);
        // (its tune's place: slowing as a wound-up box runs down, frozen where it stopped)
        float ticks = be.turned(be.getLevel().getGameTime(), partialTick);
        int figure = state.getValue(MusicBoxBlock.FIGURE);
        // (how lately a note rang: 1 on it, fading till the next - the bird's wings and the flower's petals go with it)
        float onNote = 0.0F;
        if (playing && figure != 0 && figure != 2) {
            int tick = be.tick(be.getLevel().getGameTime());
            if (tick >= 0) {
                int[] last = com.example.skyblocks.MusicBoxSongs.lastNote(be.song(), tick);
                onNote = (float) Math.exp(-(tick - last[0] + partialTick) * 0.3);
            }
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-((state.getValue(MusicBoxBlock.FACING).get2DDataValue() + 2) % 4) * 90.0F));
        poseStack.translate(-0.5F, 0.0F, -0.5F);
        // the lid, on its hinge at the back
        poseStack.pushPose();
        poseStack.translate(0.5F, 5.0F / 16.0F, 12.0F / 16.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(105.0F * ease));
        poseStack.translate(-0.5F, -5.0F / 16.0F, -12.0F / 16.0F);
        draw(LID, state, poseStack, buffers, light);
        poseStack.popPose();
        // the dancer, rising as the lid opens and turning while the tune plays
        if (ease > 0.01F) {
            poseStack.pushPose();
            poseStack.translate(0.0F, (ease - 1.0F) * 4.5F / 16.0F, 0.0F);
            poseStack.translate(0.5F, 0.0F, 0.5F);
            poseStack.mulPose(Axis.YP.rotationDegrees(ticks * (figure == 2 ? 6.0F : 4.0F)));
            poseStack.translate(-0.5F, 0.0F, -0.5F);
            figure(figure, state, poseStack, buffers, light, ticks, onNote, ease);
            poseStack.popPose();
        }
        // the key in its side, turning slowly
        poseStack.pushPose();
        poseStack.translate(13.5F / 16.0F, 2.5F / 16.0F, 0.5F);
        poseStack.mulPose(Axis.XP.rotationDegrees(-ticks * 2.0F));
        poseStack.translate(-13.5F / 16.0F, -2.5F / 16.0F, -0.5F);
        draw(KEY, state, poseStack, buffers, light);
        poseStack.popPose();
        poseStack.popPose();
    }

    /** Who turns on it: the dancer; a little bird, its wings beating on the notes; a crystal, bobbing and glowing; a flower, its petals opening on the notes. */
    private static void figure(int figure, BlockState state, PoseStack poseStack, MultiBufferSource buffers, int light, float ticks, float onNote, float ease) {
        switch (figure) {
            case 1 -> {
                draw(BIRD, state, poseStack, buffers, light);
                float flap = 8.0F + 55.0F * onNote;
                for (int side = -1; side <= 1; side += 2) {
                    poseStack.pushPose();
                    float hx = side < 0 ? 7.3F / 16.0F : 8.7F / 16.0F, hy = 7.6F / 16.0F;
                    poseStack.translate(hx, hy, 0.0F);
                    poseStack.mulPose(Axis.ZP.rotationDegrees(side * flap)); // (up and out from its side)
                    poseStack.translate(-hx, -hy, 0.0F);
                    draw(side < 0 ? WING_L : WING_R, state, poseStack, buffers, light);
                    poseStack.popPose();
                }
            }
            case 2 -> {
                poseStack.pushPose();
                poseStack.translate(0.0F, Mth.sin(ticks * 0.12F) * 0.25F / 16.0F * ease, 0.0F);
                // (it glows, more as the lid opens)
                int glow = LightTexture.pack(Math.max(LightTexture.block(light), (int) (12 * ease)), LightTexture.sky(light));
                draw(CRYSTAL, state, poseStack, buffers, glow);
                poseStack.popPose();
            }
            case 3 -> {
                draw(FLOWER, state, poseStack, buffers, light);
                // (a bud, shut, while the lid's down; open as it plays, opening wider on each note)
                float open = Mth.lerp(ease, 72.0F, 34.0F - 26.0F * onNote);
                for (int i = 0; i < 6; i++) {
                    poseStack.pushPose();
                    poseStack.translate(0.5F, 0.0F, 0.5F);
                    poseStack.mulPose(Axis.YP.rotationDegrees(i * 60.0F));
                    poseStack.translate(-0.5F, 0.0F, -0.5F);
                    poseStack.translate(0.0F, 8.62F / 16.0F, 8.3F / 16.0F);
                    poseStack.mulPose(Axis.XP.rotationDegrees(-open)); // (tipped up from its middle)
                    poseStack.translate(0.0F, -8.62F / 16.0F, -8.3F / 16.0F);
                    draw(PETAL, state, poseStack, buffers, light);
                    poseStack.popPose();
                }
            }
            default -> draw(DANCER, state, poseStack, buffers, light);
        }
    }

    private static void draw(ModelResourceLocation name, BlockState state, PoseStack poseStack, MultiBufferSource buffers, int light) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()),
                state, Minecraft.getInstance().getModelManager().getModel(name), 1.0F, 1.0F, 1.0F, light, OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY, RenderType.cutout());
    }
}
