package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * 1.20.1: block entities are given a pose that already holds the camera's turn (and view bobbing), and the
 * model-view is plain; in 1.21.1 the pose is only moved to the block and the model-view turns. The shaders of the
 * blocks ported from 1.21.1 (lava lamps, fires, the jellyfish tank, visualizer, hologram, neon sign, koi pond) work
 * out rays and positions in the world's axes, so they're handed the turn as ViewRot and take it back out.
 * <p>
 * The turn: the world's view while the world is drawn, a mirror's while its picture is, none for items in hand and
 * the GUI.
 */
@Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ViewState {
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final Matrix4f LEVEL = new Matrix4f();
    private static boolean inLevel;
    @Nullable
    private static Matrix4f override;

    private ViewState() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onStageFirst(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY && !MirrorRenderer.isRenderingReflection()
                && !com.example.skyblocks.client.iris.IrisCompat.renderingShadowPass()) {
            LEVEL.set(event.getPoseStack().last().pose());
            inLevel = true;
        }
    }

    // (not at AFTER_LEVEL: block entities' see-through batches are drawn later than that; the world's turn holds
    // until the hand or the GUI is drawn, or the next frame starts)
    @SubscribeEvent
    public static void onViewStateHand(net.minecraftforge.client.event.RenderHandEvent event) {
        inLevel = false;
    }

    @SubscribeEvent
    public static void onViewStateGui(net.minecraftforge.client.event.RenderGuiEvent.Pre event) {
        inLevel = false;
    }

    @SubscribeEvent
    public static void onViewStateFrame(net.minecraftforge.event.TickEvent.RenderTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.START) {
            inLevel = false;
        }
    }

    /** While a mirror's picture is drawn: its view (the turn in the poses it gives). null: back to the world's. */
    static void mirror(@Nullable Matrix4f view) {
        override = view == null ? null : new Matrix4f(view);
    }

    public static Matrix4f current() {
        return override != null ? override : inLevel ? LEVEL : IDENTITY;
    }

    /** The shader, with the turn now in the poses as its ViewRot (for a render type's shader state). */
    public static ShaderInstance upload(ShaderInstance shader) {
        if (shader != null) {
            Matrix4f m = current();
            float det = m.determinant();
            // (never a broken turn: the shaders invert it - NaN in a shader can turn into a black screen through blending)
            shader.safeGetUniform("ViewRot").set(Float.isFinite(det) && Math.abs(det) > 1.0e-4F ? m : IDENTITY);
        }
        return shader;
    }

}
