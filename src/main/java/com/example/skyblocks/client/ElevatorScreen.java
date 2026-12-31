package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.ElevatorPayload;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * An elevator's settings (right-click its base; sneak + right-click its cabin or a call panel): where it is and where
 * it's going, its look, its speed, and the side its floor buttons (and the crystal cabin's rail) are on. (Its floors are chosen on the buttons inside its cabin: ElevatorButtons.)
 */
public class ElevatorScreen extends Screen {
    private int wide = 276; // (fitted to the window: init)
    /** Each look's colour. */
    public static final int[] ACCENT = {0xFF6CC8FF, 0xFF7CFFCC, 0xFFE59CFF, 0xFFB09CFF, 0xFFC68CFF, 0xFFFFE08C};
    private final BlockPos base;
    private int left, top, h;
    private final Button[] skinButtons = new Button[ElevatorBaseBlockEntity.SKINS.length];
    private final Button[] speedButtons = new Button[ElevatorBaseBlockEntity.SPEEDS.length];
    private Button sideButton, redstoneButton, doorsButton, listButton, soundsButton, musicButton, lockButton;
    /** The floor you're on: its name, and (locked) who else it lets in - sent when changed (Enter, or leaving the box or the screen). */
    private int floor;
    private net.minecraft.client.gui.components.EditBox nameBox, allowedBox;
    private String nameWas = "", allowedWas = "";
    private final Button[] sizeButtons = new Button[8], heightButtons = new Button[3];

    public ElevatorScreen(BlockPos base) {
        super(Component.translatable("screen.skyblocks.elevator"));
        this.base = base;
    }

    public static void open(BlockPos base) {
        Minecraft.getInstance().setScreen(new ElevatorScreen(base));
    }

    private ElevatorBaseBlockEntity be() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(base) instanceof ElevatorBaseBlockEntity e ? e : null;
    }

    private ElevatorCabinEntity cabin(ElevatorBaseBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        List<ElevatorCabinEntity> l = mc.level.getEntitiesOfClass(ElevatorCabinEntity.class, be.shaft(), c -> c.base().equals(base));
        return l.isEmpty() ? null : l.get(0);
    }

    @Override
    protected void init() {
        // (two columns under its looks, the floor you're on along the bottom: it fits a small window)
        wide = Math.min(380, width - 12);
        h = 238;
        left = (width - wide) / 2;
        top = Math.max(2, (height - h) / 2);
        int col = (wide - 16 - 8) / 2, rx = left + 8 + col + 8;
        int sw = (wide - 16 - 5 * 3) / 6;
        for (int i = 0; i < skinButtons.length; i++) {
            final int k = i;
            skinButtons[i] = addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.elevator.skin." + ElevatorBaseBlockEntity.SKINS[i]),
                    b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.SKIN, k))).bounds(left + 8 + i * (sw + 3), top + 42, sw, 18).build());
        }
        int pw = (col - 2 * 3) / 3;
        for (int i = 0; i < speedButtons.length; i++) {
            final int k = i;
            speedButtons[i] = addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.elevator.speed." + i),
                    b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.SPEED, k))).bounds(left + 8 + i * (pw + 3), top + 78, pw, 18).build());
        }
        // its size (fitted to the shaft, or 1 .. 7 across) and its cabin's height
        int zw = (col - 7 * 2) / 8;
        for (int i = 0; i < sizeButtons.length; i++) {
            int k = i;
            sizeButtons[i] = addRenderableWidget(Button.builder(i == 0 ? Component.translatable("screen.skyblocks.elevator.size.auto") : Component.literal(i + "x" + i),
                    b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.SIZE, k))).bounds(left + 8 + i * (zw + 2), top + 114, zw, 18).build());
        }
        for (int i = 0; i < heightButtons.length; i++) {
            int k = i + 2;
            heightButtons[i] = addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.elevator.height.blocks", k),
                    b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.HEIGHT, k))).bounds(left + 8 + i * (pw + 3), top + 150, pw, 18).build());
        }
        sideButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.SIDE, 0)))
                .bounds(rx, top + 78, col, 18).build());
        sideButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.elevator.side.tip")));
        redstoneButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.REDSTONE, 0)))
                .bounds(rx, top + 100, col, 18).build());
        doorsButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.DOORS, 0)))
                .bounds(rx, top + 122, col, 18).build());
        listButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.FLOOR_LIST, 0)))
                .bounds(rx, top + 144, col, 18).build());
        listButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.elevator.floor_list.tip")));
        soundsButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.SOUNDS, 0)))
                .bounds(rx, top + 166, (col - 3) / 2, 18).build());
        soundsButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.elevator.sounds.tip")));
        musicButton = addRenderableWidget(Button.builder(Component.empty(), b -> PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.MUSIC, 0)))
                .bounds(rx + (col - 3) / 2 + 3, top + 166, col - (col - 3) / 2 - 3, 18).build());
        musicButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.elevator.music.tip")));
        // the floor you're on: its name, private or not, and who else it lets in
        ElevatorBaseBlockEntity be = be();
        floor = be != null && minecraft.player != null ? be.floorAt(minecraft.player.getY()) : 0;
        nameBox = new net.minecraft.client.gui.components.EditBox(font, left + 8, top + 188, wide - 16 - 104, 18, Component.translatable("screen.skyblocks.elevator.floor_name"));
        nameBox.setMaxLength(ElevatorBaseBlockEntity.MAX_NAME);
        nameBox.setHint(Component.translatable("screen.skyblocks.elevator.floor_name").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        nameWas = be != null ? be.name(floor) : "";
        nameBox.setValue(nameWas);
        addRenderableWidget(nameBox);
        lockButton = addRenderableWidget(Button.builder(Component.empty(), b -> {
            ElevatorBaseBlockEntity e = be();
            if (e != null) {
                PacketDistributor.sendToServer(new ElevatorPayload.Floor(base, floor, ElevatorPayload.Floor.LOCK, e.lock(floor) == null ? "1" : "0"));
            }
        }).bounds(left + wide - 8 - 100, top + 188, 100, 18).build());
        lockButton.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("screen.skyblocks.elevator.private.tip")));
        allowedBox = new net.minecraft.client.gui.components.EditBox(font, left + 8, top + 212, wide - 16, 18, Component.translatable("screen.skyblocks.elevator.allowed"));
        allowedBox.setMaxLength(200);
        allowedBox.setHint(Component.translatable("screen.skyblocks.elevator.allowed").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        ElevatorBaseBlockEntity.Lock lock = be != null ? be.lock(floor) : null;
        allowedWas = lock == null ? "" : String.join(", ", lock.allowed());
        allowedBox.setValue(allowedWas);
        addRenderableWidget(allowedBox);
    }

    /** The floor's name and its list of who it lets in: sent, if they've changed. */
    private void sendFloor() {
        if (nameBox != null && !nameBox.getValue().strip().equals(nameWas.strip())) {
            nameWas = nameBox.getValue();
            PacketDistributor.sendToServer(new ElevatorPayload.Floor(base, floor, ElevatorPayload.Floor.NAME, nameWas));
        }
        if (allowedBox != null && allowedBox.visible && !allowedBox.getValue().strip().equals(allowedWas.strip())) {
            allowedWas = allowedBox.getValue();
            PacketDistributor.sendToServer(new ElevatorPayload.Floor(base, floor, ElevatorPayload.Floor.ALLOWED, allowedWas));
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) && (nameBox.isFocused() || allowedBox.isFocused())) {
            sendFloor();
            setFocused(null);
            nameBox.setFocused(false);
            allowedBox.setFocused(false);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean wasTyping = nameBox.isFocused() || allowedBox.isFocused();
        boolean r = super.mouseClicked(mouseX, mouseY, button);
        if (wasTyping && !(nameBox.isFocused() || allowedBox.isFocused())) {
            sendFloor();
        }
        return r;
    }

    @Override
    public void onClose() {
        sendFloor();
        super.onClose();
    }

    @Override
    public void tick() {
        ElevatorBaseBlockEntity be = be();
        if (be == null || minecraft == null || minecraft.player == null || !be.shaft().inflate(8.0).contains(minecraft.player.position())) {
            onClose();
            return;
        }
        for (int i = 0; i < skinButtons.length; i++) {
            skinButtons[i].active = be.skin() != i;
        }
        for (int i = 0; i < speedButtons.length; i++) {
            speedButtons[i].active = be.speedIndex() != i;
        }
        for (int i = 0; i < sizeButtons.length; i++) {
            sizeButtons[i].active = be.sizeSetting() != i;
        }
        for (int i = 0; i < heightButtons.length; i++) {
            heightButtons[i].active = be.cabinHeight() != i + 2;
        }
        doorsButton.setMessage(Component.translatable("screen.skyblocks.elevator.doors", Component.translatable(be.doors() ? "options.on" : "options.off")));
        listButton.setMessage(Component.translatable("screen.skyblocks.elevator.floor_list", Component.translatable(be.floorList() ? "options.on" : "options.off")));
        soundsButton.setMessage(Component.translatable("screen.skyblocks.elevator.sounds", Component.translatable(be.sounds() ? "options.on" : "options.off")));
        musicButton.setMessage(Component.translatable("screen.skyblocks.elevator.music", Component.translatable(be.music() ? "options.on" : "options.off")));
        floor = Math.min(floor, be.floors().length - 1);
        ElevatorBaseBlockEntity.Lock lock = be.lock(floor);
        boolean mine = lock == null || lock.owner().equals(minecraft.player.getUUID()) || minecraft.player.hasPermissions(2);
        lockButton.setMessage(Component.translatable("screen.skyblocks.elevator.private", Component.translatable(lock != null ? "options.on" : "options.off")));
        lockButton.active = mine;
        nameBox.setEditable(mine);
        allowedBox.visible = lock != null;
        allowedBox.setEditable(mine);
        if (!nameBox.isFocused() && !be.name(floor).equals(nameWas)) {
            nameWas = be.name(floor);
            nameBox.setValue(nameWas);
        }
        String allowed = lock == null ? "" : String.join(", ", lock.allowed());
        if (!allowedBox.isFocused() && !allowed.equals(allowedWas)) {
            allowedWas = allowed;
            allowedBox.setValue(allowed);
        }
        redstoneButton.setMessage(Component.translatable("screen.skyblocks.elevator.redstone",
                Component.translatable(be.redstone() ? "options.on" : "options.off")));
        String[] sides = {"north", "south", "west", "east"};
        sideButton.setMessage(Component.translatable("screen.skyblocks.elevator.side",
                Component.translatable(be.side() < 0 ? "screen.skyblocks.elevator.side.auto" : "screen.skyblocks.elevator.side." + sides[be.side()])));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ElevatorBaseBlockEntity be = be();
        int accent = ACCENT[be != null ? be.skin() : 0];
        g.fill(left - 1, top - 1, left + wide + 1, top + h + 1, accent);
        g.fill(left, top, left + wide, top + h, 0xF0101018);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ElevatorBaseBlockEntity be = be();
        if (be == null) {
            return;
        }
        int accent = ACCENT[be.skin()];
        g.drawString(font, title, left + 8, top + 8, 0xFFF0F0FF, false);
        ElevatorCabinEntity c = cabin(be);
        Component status;
        if (c == null) {
            status = Component.translatable("screen.skyblocks.elevator.no_cabin");
        } else if (c.moving()) {
            int to = be.floorAt(c.target()) + 1;
            status = Component.translatable(c.target() > c.landing() ? "screen.skyblocks.elevator.going_up" : "screen.skyblocks.elevator.going_down", to);
        } else {
            status = Component.translatable("screen.skyblocks.elevator.at", be.floorAt(c.landing()) + 1, be.floors().length);
        }
        g.drawString(font, status, left + 8, top + 20, accent, false);
        int col = (wide - 16 - 8) / 2;
        g.drawString(font, Component.translatable("screen.skyblocks.elevator.look"), left + 8, top + 32, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.elevator.speed"), left + 8, top + 68, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.elevator.size", be.width() + "x" + be.width()), left + 8, top + 104, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.elevator.height"), left + 8, top + 140, 0xFFB8B0C8, false);
        g.drawString(font, Component.translatable("screen.skyblocks.elevator.options"), left + 8 + col + 8, top + 68, 0xFFB8B0C8, false);
        ElevatorBaseBlockEntity.Lock lock = be.lock(floor);
        Component here = lock == null || lock.owner().equals(minecraft.player.getUUID())
                ? Component.translatable("screen.skyblocks.elevator.this_floor", floor + 1)
                : Component.translatable("screen.skyblocks.elevator.this_floor_owned", floor + 1, lock.ownerName());
        g.fill(left + 8, top + 173, left + wide - 8, top + 174, 0x40FFFFFF);
        g.drawString(font, here, left + 8, top + 178, 0xFFB8B0C8, false);
    }
}
