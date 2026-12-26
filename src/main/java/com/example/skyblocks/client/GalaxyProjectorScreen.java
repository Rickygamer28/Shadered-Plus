package com.example.skyblocks.client;

import com.example.skyblocks.GalaxyProjectorBlock;
import com.example.skyblocks.GalaxyProjectorBlockEntity;
import com.example.skyblocks.GalaxyProjectorPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/** The galaxy projector's screen (sneak + right-click): its sky (eight), on / off, its constellations and planets. */
public class GalaxyProjectorScreen extends Screen {
    private static final int W = 280, H = 150, ACCENT = 0xFF8C7CFF;
    private final BlockPos pos;
    private int left, top;
    private final Button[] modes = new Button[GalaxyProjectorBlock.MODES];
    private Button lit, constellations, planets;

    public GalaxyProjectorScreen(BlockPos pos) {
        super(Component.translatable("block.skyblocks.galaxy_projector"));
        this.pos = pos;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new GalaxyProjectorScreen(pos));
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new GalaxyProjectorPayload(pos, action, value));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        int bw = (W - 16 - 4) / 2;
        for (int i = 0; i < modes.length; i++) {
            int k = i;
            modes[i] = addRenderableWidget(Button.builder(Component.translatable("message.skyblocks.galaxy_projector." + i), b -> send(GalaxyProjectorPayload.MODE, k))
                    .bounds(left + 8 + (i % 2) * (bw + 4), top + 22 + (i / 2) * 20, bw, 18).build());
        }
        // (on / off narrow, the two longer toggles wider - their words fit)
        int ow = 46, tw = (W - 16 - 8 - ow) / 2;
        lit = addRenderableWidget(Button.builder(Component.empty(), b -> send(GalaxyProjectorPayload.LIT, 0)).bounds(left + 8, top + H - 28, ow, 18).build());
        constellations = addRenderableWidget(Button.builder(Component.empty(), b -> send(GalaxyProjectorPayload.CONSTELLATIONS, 0))
                .bounds(left + 12 + ow, top + H - 28, tw, 18).build());
        planets = addRenderableWidget(Button.builder(Component.empty(), b -> send(GalaxyProjectorPayload.PLANETS, 0)).bounds(left + 16 + ow + tw, top + H - 28, tw, 18).build());
        constellations.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.galaxy_projector.constellations.tip")));
    }

    @Override
    public void tick() {
        BlockState s = minecraft.level == null ? null : minecraft.level.getBlockState(pos);
        if (s == null || !(s.getBlock() instanceof GalaxyProjectorBlock) || !(minecraft.level.getBlockEntity(pos) instanceof GalaxyProjectorBlockEntity be)
                || minecraft.player.distanceToSqr(pos.getCenter()) > 10 * 10) {
            onClose();
            return;
        }
        int mode = s.getValue(GalaxyProjectorBlock.MODE);
        for (int i = 0; i < modes.length; i++) {
            modes[i].active = mode != i;
        }
        boolean starry = GalaxySky.starry(mode);
        lit.setMessage(Component.translatable(s.getValue(GalaxyProjectorBlock.LIT) ? "screen.skyblocks.galaxy_projector.on" : "screen.skyblocks.galaxy_projector.off"));
        constellations.setMessage(Component.translatable(be.constellations() ? "screen.skyblocks.galaxy_projector.constellations_on" : "screen.skyblocks.galaxy_projector.constellations_off"));
        planets.setMessage(Component.translatable(be.planets() ? "screen.skyblocks.galaxy_projector.planets_on" : "screen.skyblocks.galaxy_projector.planets_off"));
        constellations.active = starry;
        planets.active = starry;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // (no blur: its light on the room is seen round it)
        g.fill(0, 0, width, height, 0x30000000);
        g.fill(left - 1, top - 1, left + W + 1, top + H + 1, ACCENT);
        g.fill(left, top, left + W, top + H, 0xF00C0A18);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title, left + 8, top + 8, 0xFFEDE8FF, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
