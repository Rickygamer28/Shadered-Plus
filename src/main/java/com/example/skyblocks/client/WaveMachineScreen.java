package com.example.skyblocks.client;

import com.example.skyblocks.WaveMachineBlockEntity;
import com.example.skyblocks.WaveMachinePayload;
import com.example.skyblocks.WavePool;
import java.util.function.Consumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The wave machine's screen: everything about its waves - height, speed, length, angle, choppiness, foam - with a live
 * look at them (from above, and side on); on or off, the water's colour, how hard they push, its sound, what redstone
 * does. Changes go to it as they're made (a few a second at most).
 */
public class WaveMachineScreen extends Screen {
    private static final int W = 330, H = 230, ACCENT = 0xFF4FC3F7;
    private static final int PX = 206, PY = 24, PS = 112; // the look from above
    private final BlockPos pos;
    private float waveHeight, speed, length, angle, chop, foam;
    private boolean on;
    private int colour, push, sound, redstone, reach;
    private boolean dirty, loaded;
    private int sinceSent;

    public WaveMachineScreen(BlockPos pos) {
        super(Component.translatable("block.skyblocks.wave_machine"));
        this.pos = pos;
    }

    private WaveMachineBlockEntity be() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof WaveMachineBlockEntity b ? b : null;
    }

    private int left() {
        return (width - W) / 2;
    }

    private int top() {
        return Math.max(0, (height - H) / 2);
    }

    private WavePool.Waves waves() {
        return new WavePool.Waves(waveHeight, speed, length, angle, chop, foam);
    }

    private void load() {
        WaveMachineBlockEntity be = be();
        if (be == null || loaded) return;
        loaded = true;
        WavePool.Waves w = be.waves();
        waveHeight = w.height();
        speed = w.speed();
        length = w.length();
        angle = w.angle();
        chop = w.chop();
        foam = w.foam();
        on = be.on();
        colour = be.colour();
        push = be.push();
        sound = be.sound();
        redstone = be.redstone();
        reach = be.reach();
    }

    private void changed() {
        dirty = true;
    }

    private void send() {
        CompoundTag t = new CompoundTag();
        t.put("waves", waves().clamped().save());
        t.putBoolean("on", on);
        t.putInt("colour", colour);
        t.putInt("push", push);
        t.putInt("sound", sound);
        t.putInt("redstone", redstone);
        t.putInt("reach", reach);
        PacketDistributor.sendToServer(new WaveMachinePayload(pos, t));
        dirty = false;
        sinceSent = 0;
    }

    @Override
    protected void init() {
        load();
        clearWidgets();
        int x = left(), y = top();
        int sx = x + 10, sw = 186, sy = y + 26;
        addRenderableWidget(new Slider(sx, sy, sw, "Height", 0.0, 0.5, waveHeight, v -> waveHeight = (float) v,
                v -> v < 0.005 ? "flat" : v < 0.1 ? String.format("%.2f - ripples", v) : v < 0.28 ? String.format("%.2f - waves", v) : String.format("%.2f - big waves", v)));
        addRenderableWidget(new Slider(sx, sy + 19, sw, "Speed", 0.2, 3.0, speed, v -> speed = (float) v, v -> String.format("%.1fx", v)));
        addRenderableWidget(new Slider(sx, sy + 38, sw, "Length", 2.0, 20.0, length, v -> length = (float) v, v -> String.format("%.0f blocks", v)));
        addRenderableWidget(new Slider(sx, sy + 57, sw, "Angle", -60.0, 60.0, angle, v -> angle = (float) v,
                v -> Math.abs(v) < 1.5 ? "straight" : String.format("%.0f\u00B0 %s", Math.abs(v), v < 0 ? "left" : "right")));
        addRenderableWidget(new Slider(sx, sy + 76, sw, "Chop", 0.0, 1.0, chop, v -> chop = (float) v, v -> String.format("%.0f%%", v * 100)));
        addRenderableWidget(new Slider(sx, sy + 95, sw, "Foam", 0.0, 1.0, foam, v -> foam = (float) v, v -> v < 0.01 ? "none" : String.format("%.0f%%", v * 100)));
        addRenderableWidget(new Slider(sx, sy + 114, sw, "Area", 2.0, WavePool.REACH, reach, v -> reach = (int) Math.round(v),
                v -> String.format("%d blocks out (%dx%d)", Math.round(v), Math.round(v) * 2 + 1, Math.round(v) * 2 + 1)));
        // the switches
        int by = y + H - 46, bw = (W - 28) / 3;
        var power = MachineUi.button(x + 10, by, bw, 18, Component.literal(on ? "On" : "Off"), b -> {
            on = !on;
            b.setMessage(Component.literal(on ? "On" : "Off"));
            ((MachineUi.Flat) b).lit = on;
            changed();
        }, () -> MachineUi.GOOD);
        ((MachineUi.Flat) power).lit = on;
        addRenderableWidget(power);
        addRenderableWidget(cycle(x + 14 + bw, by, bw, "Water", WavePool.COLOUR_NAMES, () -> colour, v -> colour = v, 0xFF7FD8E8));
        addRenderableWidget(cycle(x + 18 + 2 * bw, by, bw, "Push", WaveMachineBlockEntity.PUSH, () -> push, v -> push = v, 0xFFFFB347));
        addRenderableWidget(cycle(x + 10, by + 20, bw, "Sound", WaveMachineBlockEntity.SOUND, () -> sound, v -> sound = v, 0xFFB98CFF));
        addRenderableWidget(cycle(x + 14 + bw, by + 20, bw, "Redstone", WaveMachineBlockEntity.REDSTONE, () -> redstone, v -> redstone = v, 0xFFFF8A7A));
        addRenderableWidget(MachineUi.button(x + 18 + 2 * bw, by + 20, bw, 18, Component.literal("Reset"), b -> {
            WavePool.Waves d = WavePool.Waves.DEFAULT;
            waveHeight = d.height();
            speed = d.speed();
            length = d.length();
            angle = d.angle();
            chop = d.chop();
            foam = d.foam();
            changed();
            init();
        }, () -> 0xFF34405A));
    }

    private net.minecraft.client.gui.components.Button cycle(int x, int y, int w, String name, String[] values, java.util.function.IntSupplier get,
                                                             java.util.function.IntConsumer set, int accent) {
        return MachineUi.button(x, y, w, 18, Component.literal(name + ": " + values[get.getAsInt()]), b -> {
            int v = (get.getAsInt() + (hasShiftDown() ? values.length - 1 : 1)) % values.length;
            set.accept(v);
            b.setMessage(Component.literal(name + ": " + values[v]));
            changed();
        }, () -> accent);
    }

    @Override
    public void tick() {
        if (!loaded) {
            load();
            if (loaded) init();
        }
        if (be() == null) {
            onClose();
            return;
        }
        sinceSent++;
        if (dirty && sinceSent >= 4) send();
    }

    @Override
    public void removed() {
        if (dirty) send();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        int x = left(), y = top();
        WaveMachineBlockEntity be = be();
        WavePool.Surface s = be == null ? null : be.surface();
        String status;
        int sc;
        if (s == null) {
            status = "No pool in front";
            sc = MachineUi.WARN;
        } else if (!on || waveHeight < 0.005F) {
            status = "Off";
            sc = MachineUi.DIM;
        } else if (be != null && !be.running()) {
            status = "Held by redstone";
            sc = MachineUi.WARN;
        } else {
            status = "Making waves";
            sc = MachineUi.GOOD;
        }
        MachineUi.panel(g, x, y, W, H, ACCENT);
        MachineUi.header(g, font, title, Component.literal(status), x, y, W, sc);
        preview(g, x + PX, y + PY, pt);
        int ly = y + 160;
        String pool = s == null ? "Face it into a pool of still water"
                : s.count() + " blocks of water" + (s.count() >= WavePool.MAX_CELLS ? " (the most it moves)" : "");
        g.drawString(font, MachineUi.fit(font, pool, 186), x + 10, ly, s == null ? MachineUi.WARN : MachineUi.DIM, false);
        g.drawString(font, MachineUi.fit(font, "Shift-click a switch: back one.", 186), x + 10, ly + 11, MachineUi.FAINT, false);
    }

    /** The waves as set, live: from above (the machine at the bottom edge), and side on under that. */
    private void preview(GuiGraphics g, int px, int py, float pt) {
        int n = 28, cell = PS / n;
        g.fill(px - 1, py - 1, px + PS + 1, py + PS + 1, MachineUi.SLOT_EDGE);
        int base = WavePool.COLOURS[colour] >= 0 ? WavePool.COLOURS[colour] : 0x3F76E4;
        float br = (base >> 16 & 255) / 255.0F, bg = (base >> 8 & 255) / 255.0F, bb = (base & 255) / 255.0F;
        WavePool.Waves w = waves().clamped();
        boolean live = on && w.height() > 0.005F;
        double t = (minecraft != null && minecraft.level != null ? minecraft.level.getGameTime() : 0) + pt;
        float big = Math.max(0.05F, w.height());
        // (a pool fourteen blocks across, the machine at its near edge facing in)
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double wx = (i - n / 2 + 0.5) * 0.5, wz = (n - j - 0.5) * 0.5 + 0.5;
                double edge = Math.min(Math.min(i, n - 1 - i), Math.min(j, n - 1 - j)) * 0.5;
                float calm = (float) Mth.clamp(edge / 3.0, 0.0, 1.0);
                calm = calm * calm * (3 - 2 * calm);
                float h = live ? w.height(BlockPos.ZERO, Direction.SOUTH, wx, wz, t, calm) : 0.0F;
                float k = 0.55F + 0.95F * h / 0.5F;
                float fo = 0.0F;
                if (live && w.foam() > 0.0F && w.height() >= 0.08F) {
                    fo = w.crest(BlockPos.ZERO, Direction.SOUTH, wx, wz, t) * (0.25F + 0.75F * calm);
                    if (calm < 0.6F) fo = Math.max(fo, (0.6F - calm) * 2.4F * h / big);
                    fo = Mth.clamp(fo * (0.35F + 0.9F * w.foam()) * (0.6F + 0.5F * (float) Math.abs(Math.sin(wx * 3.1 + wz * 1.7))), 0.0F, 0.9F);
                }
                float r = Mth.lerp(fo, Math.min(1.0F, br * k), 0.93F), gg = Mth.lerp(fo, Math.min(1.0F, bg * k), 0.96F), b = Mth.lerp(fo, Math.min(1.0F, bb * k), 1.0F);
                int c = 0xFF000000 | (int) (r * 255) << 16 | (int) (gg * 255) << 8 | (int) (b * 255);
                g.fill(px + i * cell, py + j * cell, px + i * cell + cell, py + j * cell + cell, c);
            }
        }
        // the machine, at the bottom edge
        g.fill(px + PS / 2 - 6, py + PS - 3, px + PS / 2 + 6, py + PS + 3, 0xFF3B4149);
        g.fill(px + PS / 2 - 6, py + PS - 3, px + PS / 2 + 6, py + PS - 2, 0xFFE8B31C);
        // side on: the water's line along its way, through the middle
        int sy = py + PS + 10, sh = 34;
        g.fill(px - 1, sy - 1, px + PS + 1, sy + sh + 1, MachineUi.SLOT_EDGE);
        g.fill(px, sy, px + PS, sy + sh, 0xFF0B0F17);
        int still = sy + sh - 10;
        for (int i = 0; i < PS; i++) {
            double wz = 0.5 + i / (double) PS * 14.0;
            double[] way = w.way(Direction.SOUTH);
            float h = live ? w.height(BlockPos.ZERO, Direction.SOUTH, way[0] * wz, way[1] * wz, t, 1.0F) : 0.0F;
            int top = still - Math.round(h * 40.0F);
            int c = 0xFF000000 | (int) (br * 255 * 0.8F) << 16 | (int) (bg * 255 * 0.8F) << 8 | (int) (bb * 255 * 0.8F);
            g.fill(px + i, top, px + i + 1, sy + sh, c);
            g.fill(px + i, top, px + i + 1, top + 1, 0xFFE6F4FF);
        }
        g.fill(px, still, px + PS, still + 1, 0x55FFFFFF);
        g.drawString(font, "still water", px + 2, still + 2, MachineUi.FAINT, false);
    }

    /** A slider in the machines' look: its name, its value in words, a bar to drag. */
    private class Slider extends AbstractSliderButton {
        private final String name;
        private final double min, max;
        private final java.util.function.DoubleConsumer set;
        private final DoubleFunction<String> words;

        Slider(int x, int y, int w, String name, double min, double max, double value, java.util.function.DoubleConsumer set, DoubleFunction<String> words) {
            super(x, y, w, 16, Component.empty(), (Mth.clamp(value, min, max) - min) / (max - min));
            this.name = name;
            this.min = min;
            this.max = max;
            this.set = set;
            this.words = words;
            updateMessage();
        }

        private double real() {
            return min + (max - min) * value;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(name + ": " + words.apply(real())));
        }

        @Override
        protected void applyValue() {
            set.accept(real());
            changed();
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX(), y = getY();
            boolean hover = isHoveredOrFocused();
            g.fill(x, y, x + width, y + height, hover ? 0xFF2A3447 : 0xFF202838);
            int fill = (int) Math.round(value * (width - 2));
            g.fill(x + 1, y + height - 4, x + 1 + fill, y + height - 1, ACCENT);
            g.fill(x + 1 + fill, y + height - 4, x + width - 1, y + height - 1, 0xFF0B0F17);
            int kx = x + 1 + fill;
            g.fill(kx - 2, y + height - 6, kx + 2, y + height, hover ? 0xFFFFFFFF : 0xFFCFE6F5);
            g.drawString(font, MachineUi.fit(font, getMessage().getString(), width - 8), x + 5, y + 3, MachineUi.TEXT, false);
        }
    }
}
