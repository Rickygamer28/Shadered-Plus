package com.example.skyblocks.client;

import com.example.skyblocks.BlockSettingPayload;
import com.example.skyblocks.BlockSettings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * A block's settings (BlockSettings): a row for each - its name, and a button with its choice (click: the next one;
 * right-click: the one before). Kept up to date with the block as it changes; closes when you walk off.
 */
public class BlockSettingsScreen extends Screen {
    private static final int W = 230, ROW = 22, ACCENT = 0xFF6FB7D8;
    private final BlockPos pos;
    private final List<Property<?>> props = new ArrayList<>();
    private final List<Button> buttons = new ArrayList<>();
    private String key = "";
    private int left, top, h;

    public BlockSettingsScreen(BlockPos pos, Component title) {
        super(title);
        this.pos = pos;
    }

    public static void open(BlockPos pos) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            mc.setScreen(new BlockSettingsScreen(pos, mc.level.getBlockState(pos).getBlock().getName()));
        }
    }

    @Override
    protected void init() {
        BlockState s = minecraft.level == null ? null : minecraft.level.getBlockState(pos);
        if (s == null || !(s.getBlock() instanceof BlockSettings settings)) {
            return;
        }
        props.clear();
        buttons.clear();
        props.addAll(settings.settings());
        key = settings.settingsKey();
        h = 30 + props.size() * ROW + 6;
        left = (width - W) / 2;
        top = (height - h) / 2;
        for (int i = 0; i < props.size(); i++) {
            Property<?> p = props.get(i);
            Button b = new Button(Button.builder(Component.empty(), x -> PacketDistributor.sendToServer(new BlockSettingPayload(pos, p.getName(), false)))
                    .bounds(left + W - 8 - 104, top + 26 + i * ROW, 104, 18)) {
                @Override
                public boolean mouseClicked(double mx, double my, int button) {
                    if (button == 1 && active && visible && isMouseOver(mx, my)) { // (right-click: back one)
                        playDownSound(Minecraft.getInstance().getSoundManager());
                        PacketDistributor.sendToServer(new BlockSettingPayload(pos, p.getName(), true));
                        return true;
                    }
                    return super.mouseClicked(mx, my, button);
                }
            };
            String tip = "setting.skyblocks." + key + "." + p.getName() + ".tip";
            if (net.minecraft.client.resources.language.I18n.exists(tip)) {
                b.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(tip)));
            }
            buttons.add(addRenderableWidget(b));
        }
        tick();
    }

    @Override
    public void tick() {
        BlockState s = minecraft.level == null ? null : minecraft.level.getBlockState(pos);
        if (s == null || !(s.getBlock() instanceof BlockSettings) || minecraft.player == null || minecraft.player.distanceToSqr(pos.getCenter()) > 10 * 10) {
            onClose();
            return;
        }
        for (int i = 0; i < props.size() && i < buttons.size(); i++) {
            Property<?> p = props.get(i);
            if (!s.hasProperty(p)) continue;
            buttons.get(i).setMessage(Component.translatable("setting.skyblocks." + key + "." + p.getName() + "." + BlockSettings.index(s, p)));
        }
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // (no blur: what it changes is seen round it)
        g.fill(0, 0, width, height, 0x30000000);
        g.fill(left - 1, top - 1, left + W + 1, top + h + 1, ACCENT);
        g.fill(left, top, left + W, top + h, 0xF00A141A);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        g.drawString(font, title, left + 8, top + 9, 0xFFE6F4FA, false);
        for (int i = 0; i < props.size(); i++) {
            g.drawString(font, Component.translatable("setting.skyblocks." + key + "." + props.get(i).getName()), left + 8, top + 31 + i * ROW, 0xFFB8D4E0, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
