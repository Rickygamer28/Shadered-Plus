package com.example.skyblocks.client;

import com.example.skyblocks.ModItems;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Looking through a kaleidoscope: hold one and right-click into the air, and what you see becomes a kaleidoscope -
 * folded into mirrored wedges round the middle of a round eyepiece, slowly turning (shaders/core/kaleidoscope_view).
 * Right-click again, or put it away, to stop.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
public final class KaleidoscopeView {
    private KaleidoscopeView() {}

    private static ShaderInstance shader;
    private static TextureTarget copy;
    private static boolean looking;
    /** When it was put to the eye (seconds): the eyepiece opening. */
    private static double openedAt;
    private static long toggledAt = Long.MIN_VALUE;
    /** (the render test: looking through one, whatever's held) */
    static boolean testLooking;

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        private Shaders() {}

        @SubscribeEvent
        public static void register(RegisterShadersEvent event) {
            ShaderLoad.register(event, ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "kaleidoscope_view"), DefaultVertexFormat.POSITION_TEX,
                    s -> shader = s);
        }
    }

    public static boolean looking() {
        return looking || testLooking;
    }

    private static boolean holding(Player p) {
        return p.getMainHandItem().is(ModItems.KALEIDOSCOPE.get()) || p.getOffhandItem().is(ModItems.KALEIDOSCOPE.get());
    }

    /** Right-clicked into the air with one: to the eye, or away from it. */
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickItem event) {
        if (!event.getLevel().isClientSide || !event.getItemStack().is(ModItems.KALEIDOSCOPE.get())) {
            return;
        }
        long tick = event.getLevel().getGameTime();
        if (tick == toggledAt) return; // (one in each hand: one click)
        toggledAt = tick;
        looking = !looking;
        openedAt = LavaLampRenderer.seconds();
        Player p = event.getEntity();
        p.level().playLocalSound(p.getX(), p.getEyeY(), p.getZ(), looking ? SoundEvents.SPYGLASS_USE : SoundEvents.SPYGLASS_STOP_USING,
                SoundSource.PLAYERS, 1.0F, looking ? 1.15F : 1.0F, false);
        if (looking) p.level().playLocalSound(p.getX(), p.getEyeY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.4F, 1.5F, false);
    }

    /** (Put away, or a screen opened: not looking any more.) */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (looking && (mc.player == null || !holding(mc.player) || mc.screen != null)) {
            looking = false;
        }
    }

    /** (The hand, with the kaleidoscope held up to the eye: not seen.) */
    @SubscribeEvent
    public static void onHand(RenderHandEvent event) {
        if (looking()) event.setCanceled(true);
    }

    /** The world, as seen through it - under the hotbar and chat. */
    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Pre event) {
        if (!looking() || shader == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        event.getGuiGraphics().flush();
        RenderTarget main = mc.getMainRenderTarget();
        if (copy == null) {
            copy = new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        } else if (copy.width != main.width || copy.height != main.height) {
            copy.resize(main.width, main.height, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        main.bindWrite(true);
        double now = LavaLampRenderer.seconds();
        shader.setSampler("DiffuseSampler", copy.getColorTextureId());
        shader.safeGetUniform("Turn").set((float) (now % 3600.0));
        shader.safeGetUniform("Aspect").set(main.width / (float) Math.max(1, main.height));
        shader.safeGetUniform("Open").set(testLooking ? 1.0F : (float) Math.min(1.0, (now - openedAt) / 0.35));
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        RenderSystem.setShader(() -> shader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.addVertex(-1.0F, -1.0F, 0.0F).setUv(0.0F, 0.0F);
        b.addVertex(1.0F, -1.0F, 0.0F).setUv(1.0F, 0.0F);
        b.addVertex(1.0F, 1.0F, 0.0F).setUv(1.0F, 1.0F);
        b.addVertex(-1.0F, 1.0F, 0.0F).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }
}
