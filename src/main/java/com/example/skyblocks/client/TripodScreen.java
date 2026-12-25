package com.example.skyblocks.client;

import com.example.skyblocks.TripodBlockEntity;
import com.example.skyblocks.TripodPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/** A tripod's settings (TripodBlock: sneak + empty hand): its timer, turning and tilting its camera, taking it back. */
public class TripodScreen extends Screen {
    private static final int W = 196, H = 150;
    private final BlockPos pos;
    private Button timer, start, take;

    public TripodScreen(BlockPos pos) {
        super(Component.translatable("screen.skyblocks.tripod"));
        this.pos = pos;
    }

    private TripodBlockEntity tripod() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof TripodBlockEntity be ? be : null;
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new TripodPayloads.Action(pos, action, value));
    }

    @Override
    protected void init() {
        int x = (width - W) / 2 + 10, y = (height - H) / 2 + 24, bw = W - 20, half = (bw - 4) / 2;
        timer = addRenderableWidget(Button.builder(Component.empty(), b -> {
            TripodBlockEntity be = tripod();
            if (be != null) {
                int[] t = TripodBlockEntity.TIMERS;
                int i = 0;
                while (i < t.length && t[i] != be.seconds()) {
                    i++;
                }
                send(TripodPayloads.TIMER, t[(i + 1) % t.length]);
            }
        }).bounds(x, y, bw, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.tripod.left"), b -> send(TripodPayloads.TURN, -15))
                .bounds(x, y + 24, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.tripod.right"), b -> send(TripodPayloads.TURN, 15))
                .bounds(x + half + 4, y + 24, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.tripod.up"), b -> send(TripodPayloads.TILT, -10))
                .bounds(x, y + 48, half, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.tripod.down"), b -> send(TripodPayloads.TILT, 10))
                .bounds(x + half + 4, y + 48, half, 20).build());
        start = addRenderableWidget(Button.builder(Component.empty(), b -> {
            TripodBlockEntity be = tripod();
            send(TripodPayloads.START, 0);
            if (be != null && !be.counting()) {
                onClose(); // (off to get in the picture)
            }
        }).bounds(x, y + 76, half, 20).build());
        take = addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.tripod.take"), b -> {
            send(TripodPayloads.TAKE_CAMERA, 0);
            onClose();
        }).bounds(x + half + 4, y + 76, half, 20).build());
        refresh();
    }

    private void refresh() {
        TripodBlockEntity be = tripod();
        boolean camera = be != null && !be.camera().isEmpty();
        timer.setMessage(Component.translatable("screen.skyblocks.tripod.timer", be == null ? 5 : be.seconds()));
        start.setMessage(Component.translatable(be != null && be.counting() ? "screen.skyblocks.tripod.stop" : "screen.skyblocks.tripod.start"));
        start.active = camera;
        take.active = camera;
    }

    @Override
    public void tick() {
        if (tripod() == null || minecraft.player == null || minecraft.player.distanceToSqr(pos.getCenter()) > 64) {
            onClose();
            return;
        }
        refresh();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x = (width - W) / 2, y = (height - H) / 2;
        g.drawCenteredString(font, title, width / 2, y + 8, 0xFFFFFFFF);
        TripodBlockEntity be = tripod();
        if (be != null) {
            Component facing = be.camera().isEmpty() ? Component.translatable("screen.skyblocks.tripod.empty")
                    : Component.translatable("screen.skyblocks.tripod.facing", compass(be.yaw()), Math.round(-be.pitch()));
            g.drawCenteredString(font, facing, width / 2, y + H - 26, 0xFFB8C4D0);
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = (width - W) / 2, y = (height - H) / 2;
        g.fill(x, y, x + W, y + H, 0xE0181C22);
        g.renderOutline(x, y, W, H, 0xFF5A6878);
    }

    /** A direction's name (north, north-east...) from a yaw. */
    private static Component compass(float yaw) {
        String[] names = {"south", "south_west", "west", "north_west", "north", "north_east", "east", "south_east"};
        int i = Math.floorMod(Math.round(Mth.wrapDegrees(yaw) / 45.0F), 8);
        return Component.translatable("screen.skyblocks.tripod.dir." + names[i]);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
