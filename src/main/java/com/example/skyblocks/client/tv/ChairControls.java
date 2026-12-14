package com.example.skyblocks.client.tv;

import com.example.skyblocks.ChairSeatEntity;
import com.example.skyblocks.SkyBlocksMod;
import com.example.skyblocks.TelevisionBlockEntity;
import com.example.skyblocks.TelevisionPayload;
import com.example.skyblocks.client.ClientAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.client.event.InputEvent;
import com.example.skyblocks.compat.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Sitting in a gaming chair, the keys drive the nearest monitor (or television) - Space plays or pauses, Left and
 * Right go back or on 10 seconds, Up and Down turn it up or down, N skips to the next (in its queue, or its
 * playlist). Only while sitting in the chair, with no window open.
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, value = Dist.CLIENT, bus = net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE)
public final class ChairControls {
    private ChairControls() {}

    @SubscribeEvent
    public static void onKey(InputEvent.Key event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || event.getAction() == GLFW.GLFW_RELEASE
                || !(mc.player.getVehicle() instanceof ChairSeatEntity seat)) {
            return;
        }
        int key = event.getKey();
        boolean repeat = event.getAction() == GLFW.GLFW_REPEAT;
        if (key != GLFW.GLFW_KEY_SPACE && key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT && key != GLFW.GLFW_KEY_UP
                && key != GLFW.GLFW_KEY_DOWN && key != GLFW.GLFW_KEY_N) {
            return;
        }
        if (repeat && (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_N)) return;
        BlockPos at = ClientAccess.nearestScreen(seat.chair());
        if (at == null || !(mc.level.getBlockEntity(at) instanceof TelevisionBlockEntity tv)) {
            mc.player.displayClientMessage(Component.translatable("message.skyblocks.no_monitor"), true);
            return;
        }
        if (tv.source().isEmpty()) {
            mc.player.displayClientMessage(Component.literal("Nothing's playing - use the keyboard to find something"), true);
            return;
        }
        String said;
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> {
                send(at, tv.paused() ? TelevisionPayload.PLAY : TelevisionPayload.PAUSE, "", 0);
                said = tv.paused() ? "Playing" : "Paused";
            }
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                long d = key == GLFW.GLFW_KEY_LEFT ? -10000 : 10000;
                long to = Math.max(0, tv.position(0) + d);
                send(at, TelevisionPayload.SEEK, "", to);
                said = (d < 0 ? "Back to " : "On to ") + time(to);
            }
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                int v = Math.max(0, Math.min(100, tv.volume() + (key == GLFW.GLFW_KEY_UP ? 10 : -10)));
                send(at, TelevisionPayload.VOLUME, "", v);
                said = "Volume " + v + "%";
            }
            default -> {
                if (tv.queueSize() > 0) {
                    send(at, TelevisionPayload.QUEUE_NEXT, tv.source(), 0);
                    said = "Next in the queue";
                } else if (Playlist.is(tv.source())) {
                    send(at, TelevisionPayload.GOTO, "", ((long) tv.item() << 32) | ((tv.item() + 1) & 0xFFFFFFFFL));
                    said = "Next";
                } else {
                    said = "Nothing next (no queue or playlist)";
                }
            }
        }
        mc.player.displayClientMessage(Component.literal(said), true);
    }

    private static void send(BlockPos at, int action, String text, long value) {
        PacketDistributor.sendToServer(new TelevisionPayload(at, action, text, value));
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return s / 60 + ":" + String.format("%02d", s % 60);
    }
}
