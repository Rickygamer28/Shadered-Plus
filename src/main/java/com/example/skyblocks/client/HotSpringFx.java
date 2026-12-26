package com.example.skyblocks.client;

import com.example.skyblocks.HotSpringBlock;
import com.example.skyblocks.ModParticles;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * A hot spring, felt: getting in sends up a cloud of steam and a soft splash, and sitting in it a warm glow
 * creeps in round the edges of your view, fading as you climb out.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class HotSpringFx {
    private HotSpringFx() {}

    private static final ResourceLocation VIGNETTE = ResourceLocation.withDefaultNamespace("textures/misc/vignette.png");
    /** Who was in a spring last tick (by id), and when: a new arrival gets its cloud of steam. */
    private static final it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap IN = new it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap();
    private static float warm;
    private static long warmAt;
    /** (The render test: the glow forced full.) */
    public static boolean testWarm;

    /** An entity in a spring's water this tick (on this client). */
    public static void inside(Entity entity, BlockPos pos) {
        var level = entity.level();
        long now = level.getGameTime();
        long last = IN.getOrDefault(entity.getId(), Long.MIN_VALUE);
        IN.put(entity.getId(), now);
        if (last >= now - 10) {
            return;
        }
        if (IN.size() > 256) {
            IN.int2LongEntrySet().removeIf(e -> e.getLongValue() < now - 40);
        }
        // in: a burst of steam round it, a soft splash
        var r = level.random;
        double w = Math.max(entity.getBbWidth(), 0.4);
        for (int i = 0; i < 14; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = w * (0.4 + 0.5 * r.nextDouble());
            level.addParticle(ModParticles.STEAM.get(), entity.getX() + Math.cos(a) * d, pos.getY() + HotSpringBlock.SURFACE + 0.03,
                    entity.getZ() + Math.sin(a) * d, Math.cos(a) * 0.02, 0.025 + r.nextDouble() * 0.03, Math.sin(a) * 0.02);
        }
        level.playLocalSound(entity.getX(), pos.getY() + HotSpringBlock.SURFACE, entity.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.NEUTRAL,
                0.25F, 1.4F + r.nextFloat() * 0.2F, false);
    }

    private static boolean soaking(Minecraft mc) {
        if (testWarm) return true;
        if (mc.player == null || mc.level == null) return false;
        BlockPos at = mc.player.blockPosition();
        return mc.level.getBlockState(at).getBlock() instanceof HotSpringBlock && mc.player.getY() <= at.getY() + HotSpringBlock.SURFACE;
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = warmAt == 0L ? 0.0F : Math.min((now - warmAt) / 1.0e9F, 0.25F);
        warmAt = now;
        warm = testWarm ? 1.0F : Math.max(0.0F, Math.min(1.0F, warm + (soaking(mc) ? dt / 2.5F : -dt / 1.5F)));
        if (warm <= 0.0F || mc.options.hideGui && !testWarm) {
            return;
        }
        float k = warm * warm * (3.0F - 2.0F * warm);
        float breathe = 0.88F + 0.12F * (float) Math.sin(now / 1.0e9 * 1.3);
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        // (the game's own vignette, added on in a warm orange: bright at the edges, clear in the middle)
        RenderSystem.disableDepthTest(); // (as the game's own vignette: over everything)
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        float a = 0.42F * k * breathe;
        g.setColor(1.0F * a, 0.55F * a, 0.25F * a, 1.0F);
        g.blit(VIGNETTE, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        // (and a warm haze rising from below, fading towards the top)
        int haze = (int) (60 * k * breathe);
        g.fillGradient(0, h / 2, w, h, 0x00FF9A50, haze << 24 | 0xFF9A50);
        g.fillGradient(0, 0, w, h / 4, (int) (haze * 0.6F) << 24 | 0xFFB070, 0x00FFB070);
    }
}
