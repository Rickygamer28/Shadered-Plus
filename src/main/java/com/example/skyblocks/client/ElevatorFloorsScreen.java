package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.ElevatorPayload;
import com.example.skyblocks.SkyBlocksMod;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * An elevator's floors as a list (when it's set to: its call panels open it, and the panel of buttons inside its cabin
 * does, clicked beside its buttons): every floor, its number and name, where the cabin is and where it's going, the
 * private ones you can't stop at. From a call panel: call it here, or pick where you're going - it comes, and once you're
 * in it, takes you there. In the cabin: it goes there.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public class ElevatorFloorsScreen extends Screen {
    private static final int W = 230, ROW = 20;
    private final BlockPos base;
    /** The floor of the call panel it was opened at (-1: in the cabin). */
    private final int from;
    private int scroll, rows, left, top;
    private int shownFloors = -1;

    /** (A floor picked at a call panel: sent once you're in the cabin, there.) */
    private static BlockPos pendingBase;
    private static int pendingFrom, pendingTo;
    private static long pendingUntil;

    public ElevatorFloorsScreen(BlockPos base, int from) {
        super(Component.translatable("screen.skyblocks.elevator.floors"));
        this.base = base;
        this.from = from;
    }

    public static void open(BlockPos base, int from) {
        Minecraft.getInstance().setScreen(new ElevatorFloorsScreen(base, from));
    }

    private ElevatorBaseBlockEntity be() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.getBlockEntity(base) instanceof ElevatorBaseBlockEntity e ? e : null;
    }

    private static ElevatorCabinEntity cabin(ElevatorBaseBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        List<ElevatorCabinEntity> l = mc.level.getEntitiesOfClass(ElevatorCabinEntity.class, be.shaft(), c -> c.base().equals(be.getBlockPos()));
        return l.isEmpty() ? null : l.get(0);
    }

    /** Whether the player's standing in the cabin. */
    private static boolean inCabin(ElevatorBaseBlockEntity be, ElevatorCabinEntity c) {
        Minecraft mc = Minecraft.getInstance();
        return c != null && mc.player != null && ElevatorBaseBlockEntity.standingIn(mc.player, be.centreX(), be.centreZ(), be.width() / 2.0, c.landing());
    }

    @Override
    protected void init() {
        ElevatorBaseBlockEntity be = be();
        if (be == null) {
            return;
        }
        int n = be.floors().length;
        shownFloors = n;
        rows = Math.max(3, Math.min(n, (height - 90) / ROW));
        scroll = Math.max(0, Math.min(scroll, n - rows));
        left = (width - W) / 2;
        int listH = rows * ROW;
        top = (height - listH - 64) / 2;
        ElevatorCabinEntity c = cabin(be);
        boolean inside = from < 0 || inCabin(be, c);
        // top floor first
        for (int r = 0; r < rows; r++) {
            int floor = n - 1 - (scroll + r);
            if (floor < 0) {
                break;
            }
            int f = floor;
            Button b = addRenderableWidget(Button.builder(Component.empty(), btn -> pick(f)).bounds(left + 6, top + 30 + r * ROW, W - 12, ROW - 2).build());
            b.active = minecraft.player != null && be.mayUse(minecraft.player, floor) && !(inside && from < 0 && c != null && !c.moving()
                    && be.floorAt(c.landing()) == floor);
        }
        if (from >= 0) {
            addRenderableWidget(Button.builder(Component.translatable("screen.skyblocks.elevator.call_here"), btn -> pick(from))
                    .bounds(left + 6, top + 36 + listH, (W - 16) / 2, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), btn -> onClose())
                .bounds(from >= 0 ? left + 10 + (W - 16) / 2 : left + (W - 100) / 2, top + 36 + listH, from >= 0 ? (W - 16) / 2 : 100, 20).build());
    }

    /** A floor picked: from the cabin, it goes there; from a call panel, it's called here (and takes you there once you're in). */
    private void pick(int floor) {
        ElevatorBaseBlockEntity be = be();
        if (be == null) {
            return;
        }
        ElevatorCabinEntity c = cabin(be);
        if (from < 0 || inCabin(be, c) || floor == from) {
            PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.GO, floor));
        } else {
            PacketDistributor.sendToServer(new ElevatorPayload(base, ElevatorPayload.GO, from));
            pendingBase = base;
            pendingFrom = from;
            pendingTo = floor;
            pendingUntil = minecraft.level.getGameTime() + 20 * 90;
            minecraft.player.displayClientMessage(Component.translatable("message.skyblocks.elevator.picked", be.floorLabel(floor)).withStyle(ChatFormatting.AQUA), true);
        }
        minecraft.player.playSound(net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, 0.5F, 1.6F);
        onClose();
    }

    /** A floor picked at a call panel: sent once you're in the cabin, stopped at that panel's floor. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (pendingBase == null || mc.level == null || mc.player == null) {
            return;
        }
        if (mc.level.getGameTime() > pendingUntil || !(mc.level.getBlockEntity(pendingBase) instanceof ElevatorBaseBlockEntity be)
                || !be.shaft().inflate(8.0).contains(mc.player.position())) {
            pendingBase = null;
            return;
        }
        ElevatorCabinEntity c = cabin(be);
        if (c != null && !c.moving() && be.floorAt(c.landing()) == pendingFrom && inCabin(be, c)) {
            PacketDistributor.sendToServer(new ElevatorPayload(pendingBase, ElevatorPayload.GO, pendingTo));
            pendingBase = null;
        }
    }

    @Override
    public void tick() {
        ElevatorBaseBlockEntity be = be();
        if (be == null || minecraft.player == null || !be.shaft().inflate(8.0).contains(minecraft.player.position())) {
            onClose();
            return;
        }
        if (be.floors().length != shownFloors) {
            rebuildWidgets();
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        ElevatorBaseBlockEntity be = be();
        if (be != null && be.floors().length > rows && scrollY != 0) {
            scroll = Math.max(0, Math.min(be.floors().length - rows, scroll + (scrollY > 0 ? -1 : 1)));
            rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ElevatorBaseBlockEntity be = be();
        int accent = ElevatorScreen.ACCENT[be != null ? be.skin() : 0];
        int h = rows * ROW + 64;
        g.fill(left - 1, top - 1, left + W + 1, top + h + 1, accent);
        g.fill(left, top, left + W, top + h, 0xF0101018);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ElevatorBaseBlockEntity be = be();
        if (be == null || minecraft.player == null) {
            return;
        }
        int accent = ElevatorScreen.ACCENT[be.skin()];
        ElevatorCabinEntity c = cabin(be);
        int at = c == null ? 0 : be.floorAt(c.shownLanding(partialTick)), to = c == null ? at : be.floorAt(c.target());
        boolean moving = c != null && c.moving();
        g.drawString(font, title, left + 8, top + 8, 0xFFF0F0FF, false);
        Component status = from >= 0 ? Component.translatable("screen.skyblocks.elevator.you_are", be.floorLabel(from)) : Component.translatable(
                moving ? (to > at ? "screen.skyblocks.elevator.going_up" : "screen.skyblocks.elevator.going_down") : "screen.skyblocks.elevator.at",
                moving ? to + 1 : at + 1, be.floors().length);
        g.drawString(font, status, left + 8, top + 18, accent, false);
        int n = be.floors().length;
        for (int r = 0; r < rows; r++) {
            int floor = n - 1 - (scroll + r);
            if (floor < 0) {
                break;
            }
            int y = top + 30 + r * ROW + 5;
            boolean allowed = be.mayUse(minecraft.player, floor);
            String name = be.name(floor);
            g.drawString(font, String.valueOf(floor + 1), left + 14, y, allowed ? 0xFF000000 | accent : 0xFF884848, true);
            MutableComponent label = Component.literal(name.isEmpty() ? "" : name);
            if (floor == from) {
                label = label.append(Component.translatable(name.isEmpty() ? "screen.skyblocks.elevator.here_only" : "screen.skyblocks.elevator.here")
                        .withStyle(ChatFormatting.GRAY));
            }
            g.drawString(font, label, left + 36, y, allowed ? 0xFFFFFFFF : 0xFF9A8A8A, true);
            // where the cabin is (or where it's going), and the private floors
            String mark = "";
            int colour = 0xFF000000 | accent;
            if (!allowed) {
                ElevatorBaseBlockEntity.Lock lock = be.lock(floor);
                mark = Component.translatable("screen.skyblocks.elevator.private_of", lock == null ? "" : lock.ownerName()).getString();
                colour = 0xFFE06060;
            } else if (floor == at && !moving) {
                mark = "\u25CF";
            } else if (floor == to && moving) {
                mark = (to > at ? "\u25B2" : "\u25BC");
            } else if (floor == at && moving) {
                mark = "\u2022";
            }
            if (!mark.isEmpty()) {
                g.drawString(font, mark, left + W - 14 - font.width(mark), y, colour, true);
            }
        }
        if (n > rows) {
            // (a little bar: how far down the list it's scrolled)
            int listH = rows * ROW, barH = Math.max(10, listH * rows / n), barY = top + 30 + (listH - barH) * scroll / Math.max(1, n - rows);
            g.fill(left + W - 4, barY, left + W - 2, barY + barH, 0xA0FFFFFF);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
