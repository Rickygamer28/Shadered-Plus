package com.example.skyblocks.client;

import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Opening your pocket player's screen without holding it - put away in your inventory, or worn in a curio slot: a key
 * (O, set in Controls) and a button on the inventory screen (and Curios' own), there while you carry one.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT)
public final class PocketPlayerKey {
    public static final KeyMapping OPEN = new KeyMapping("key.skyblocks.pocket_player", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.skyblocks");
    private static Button button;

    private PocketPlayerKey() {}

    @EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Keys {
        private Keys() {}

        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }
    }

    private static void open() {
        Minecraft mc = Minecraft.getInstance();
        int slot = TelevisionScreen.pocketSlot();
        if (slot < 0) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable("message.skyblocks.no_pocket_player"), true);
            }
            return;
        }
        mc.setScreen(TelevisionScreen.tablet(slot));
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) {
            if (mc.screen == null && mc.player != null) {
                open();
            }
        }
    }

    private static boolean inventory(Screen screen) {
        return screen instanceof InventoryScreen || screen instanceof AbstractContainerScreen<?> && screen.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("curios");
    }

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        button = null;
        if (!inventory(event.getScreen()) || TelevisionScreen.pocketSlot() < 0) {
            return;
        }
        AbstractContainerScreen<?> s = (AbstractContainerScreen<?>) event.getScreen();
        button = Button.builder(Component.literal("\u266B"), b -> open()).bounds(s.getGuiLeft() + s.getXSize() - 20, s.getGuiTop() - 20, 20, 18)
                .tooltip(Tooltip.create(Component.translatable("button.skyblocks.pocket_player"))).build();
        event.addListener(button);
    }

    /** Kept at the inventory's corner as it moves (the recipe book opened or shut). */
    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Pre event) {
        if (button != null && event.getScreen() instanceof AbstractContainerScreen<?> s && inventory(s)) {
            button.setX(s.getGuiLeft() + s.getXSize() - 20);
            button.setY(s.getGuiTop() - 20);
        }
    }
}
