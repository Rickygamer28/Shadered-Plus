package com.example.skyblocks.client;

import com.example.skyblocks.PowerCoreBlockEntity;
import com.example.skyblocks.PowerCorePayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A power core's graph (its screen and a core monitor's): what it held over 10 minutes, an hour or a day - a filled curve
 * in its look's colour - with energy in (green) and out (orange) over it; hover for the values then. The history comes
 * from the server when asked (PowerCorePayload.History), asked again every few seconds while it's shown.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.example.skyblocks.SkyBlocksMod.MOD_ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.GAME,
        value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class EnergyGraph {
    private EnergyGraph() {}

    public record Data(long capacity, long[] stored, long[] in, long[] out, long at) {}

    private static final Map<String, Data> GOT = new HashMap<>();
    private static final Map<String, Long> ASKED = new HashMap<>();

    private static String key(BlockPos pos, int span) {
        return pos.asLong() + ":" + span;
    }

    public static void received(BlockPos pos, int span, long capacity, long[] stored, long[] in, long[] out) {
        GOT.put(key(pos, span), new Data(capacity, stored, in, out, System.currentTimeMillis()));
    }

    /** The history last got (asked for again if it's a few seconds old): null until it comes. */
    public static Data get(BlockPos pos, int span, boolean monitor) {
        String k = key(pos, span);
        long now = System.currentTimeMillis();
        Long asked = ASKED.get(k);
        if (asked == null || now - asked > 4000) {
            ASKED.put(k, now);
            PacketDistributor.sendToServer(new PowerCorePayload.HistoryRequest(pos, span, monitor));
        }
        return GOT.get(k);
    }

    /** "10 min", "1 hour", "24 hours". */
    public static Component spanName(int span) {
        return Component.translatable("screen.skyblocks.power_core.span." + span);
    }

    /** The graph drawn in x, y, w, h; the values under the mouse shown. */
    public static void draw(GuiGraphics g, Font font, int x, int y, int w, int h, Data d, int span, int accent, int mouseX, int mouseY) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, MachineUi.SLOT_EDGE);
        g.fill(x, y, x + w, y + h, MachineUi.TRACK);
        for (int i = 1; i < 4; i++) {
            g.fill(x, y + h * i / 4, x + w, y + h * i / 4 + 1, 0x18FFFFFF);
        }
        int n = d == null ? 0 : d.stored().length;
        if (n < 2) {
            g.drawCenteredString(font, Component.translatable(d == null ? "screen.skyblocks.power_core.graph_wait" : "screen.skyblocks.power_core.graph_soon"),
                    x + w / 2, y + h / 2 - 4, MachineUi.FAINT);
            return;
        }
        int points = PowerCoreBlockEntity.POINTS;
        long peak = 1;
        for (int i = 0; i < n; i++) {
            peak = Math.max(peak, Math.max(d.in()[i], d.out()[i]));
        }
        // (the newest on the right; the span's whole width is 120 points)
        float step = w / (float) (points - 1);
        float x0 = x + w - (n - 1) * step;
        int prevS = -1, prevI = -1, prevO = -1, prevX = -1;
        for (int i = 0; i < n; i++) {
            int px = Math.round(x0 + i * step);
            double full = Math.min(1.0, d.stored()[i] / (double) Math.max(1, d.capacity()));
            int sy = y + h - 1 - (int) Math.round((h - 2) * full);
            int iy = y + h - 1 - (int) Math.round((h - 2) * (d.in()[i] / (double) peak));
            int oy = y + h - 1 - (int) Math.round((h - 2) * (d.out()[i] / (double) peak));
            if (prevX >= 0) {
                for (int cx = prevX; cx <= px; cx++) {
                    float t = px == prevX ? 1.0F : (cx - prevX) / (float) (px - prevX);
                    int cy = Math.round(prevS + (sy - prevS) * t);
                    g.fill(cx, cy, cx + 1, y + h, (accent & 0xFFFFFF) | 0x50000000);
                    g.fill(cx, cy, cx + 1, cy + 1, accent);
                }
                line(g, prevX, prevI, px, iy, MachineUi.GOOD);
                line(g, prevX, prevO, px, oy, MachineUi.BAD);
            }
            prevX = px;
            prevS = sy;
            prevI = iy;
            prevO = oy;
        }
        g.drawString(font, "100%", x + 2, y + 2, 0x90FFFFFF, false);
        String rate = PowerCoreBlockEntity.fe(peak) + "/t";
        g.drawString(font, rate, x + w - 2 - font.width(rate), y + 2, 0x90FFFFFF, false);
        // under the mouse: when, how full, energy in and out
        if (mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h && mouseX >= x0 - step / 2) {
            int i = Math.max(0, Math.min(n - 1, Math.round((mouseX - x0) / step)));
            int px = Math.round(x0 + i * step);
            g.fill(px, y, px + 1, y + h, 0x60FFFFFF);
            long secondsAgo = (long) (n - 1 - i) * PowerCoreBlockEntity.STEP_SECONDS[span];
            double full = Math.min(1.0, d.stored()[i] / (double) Math.max(1, d.capacity()));
            g.renderComponentTooltip(font, List.of(
                    secondsAgo <= 0 ? Component.translatable("screen.skyblocks.power_core.now") : Component.translatable("screen.skyblocks.power_core.ago", ago(secondsAgo)),
                    Component.literal(String.format(java.util.Locale.ROOT, "%.1f%% (%s)", full * 100, PowerCoreBlockEntity.fe(d.stored()[i]))).withColor(accent),
                    Component.translatable("screen.skyblocks.power_core.in", PowerCoreBlockEntity.fe(d.in()[i])).withColor(MachineUi.GOOD),
                    Component.translatable("screen.skyblocks.power_core.out", PowerCoreBlockEntity.fe(d.out()[i])).withColor(MachineUi.BAD)), mouseX, mouseY);
        }
    }

    private static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int colour) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int s = 0; s <= steps; s++) {
            int px = x0 + (x1 - x0) * s / steps, py = y0 + (y1 - y0) * s / steps;
            g.fill(px, py, px + 1, py + 1, colour);
        }
    }

    /** "45 s", "12 min", "3 h 20 min". */
    static Component ago(long seconds) {
        if (seconds < 60) {
            return Component.literal(seconds + " s");
        }
        if (seconds < 3600) {
            return Component.literal((seconds / 60) + " min");
        }
        return Component.literal((seconds / 3600) + " h " + (seconds % 3600 / 60) + " min");
    }

    /** (Leaving a world: its cores' histories are its own.) */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onLeave(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        GOT.clear();
        ASKED.clear();
    }
}
