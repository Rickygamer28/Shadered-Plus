package com.example.skyblocks.client;

import com.example.skyblocks.ElevatorBaseBlockEntity;
import com.example.skyblocks.ElevatorCabinEntity;
import com.example.skyblocks.ElevatorPayload;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

/**
 * The floor buttons inside an elevator's cabin: a panel of glowing buttons on one side of it (as set on its screen, or
 * the side with the most wall) - a button for each floor, numbered from the bottom, floor 1 at the bottom left.
 * Look at one and click (either button): the cabin goes there. The floor it's at is lit, the one it's going to blinks,
 * the one you're looking at shows it. Drawn with the cabin (ElevatorRenderer); clicks worked out here, by where you look.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class ElevatorButtons {
    /** The panel's distance from the shaft's middle; its lowest buttons' middle over the cabin's floor. */
    private static final float LOW = 1.0F;
    /** (Set to open the list of floors: a strip under the buttons that says so.) */
    private static final float LIST_TAB = 0.09F;

    /** How far its panel is out from the shaft's middle: just in from the wall. */
    static float out(ElevatorBaseBlockEntity be) {
        return be.width() / 2.0F - 0.18F;
    }

    private ElevatorButtons() {}

    /** The panel's buttons, laid out: how many across, how big, how far apart. */
    record Layout(int side, int cols, int rows, float size, float gap) {
        /** Button i's middle: across (to your right as you face the panel), and up from the cabin's floor. */
        float u(int i) {
            return ((i % cols) - (cols - 1) / 2.0F) * (size + gap);
        }

        float v(int i) {
            return LOW + (i / cols) * (size + gap);
        }
    }

    static Layout layout(ElevatorBaseBlockEntity be) {
        int n = be.floors().length;
        int cols = Math.max(Math.min(n, 4), (n + 5) / 6);
        int rows = (n + cols - 1) / cols;
        float size = Math.min(0.2F, 1.9F / cols - 0.05F);
        return new Layout(side(be), cols, rows, size, Math.min(0.06F, size * 0.3F));
    }

    /**
     * The side its buttons (and the crystal cabin's rail) are on (0 north, 1 south, 2 west, 3 east): as set on its screen,
     * or worked out - the side with the most wall up the shaft (its middle block), north if none has any.
     */
    static int side(ElevatorBaseBlockEntity be) {
        if (be.side() >= 0) {
            return be.side();
        }
        Level level = be.getLevel();
        if (level == null) {
            return 0;
        }
        if (level.getGameTime() - be.clientPanelAt < 40 && level.getGameTime() >= be.clientPanelAt) {
            return be.clientPanelSide;
        }
        be.clientPanelAt = level.getGameTime();
        // (the block just outside the middle of each side)
        int mx = be.x0() + (be.width() - 1) / 2, mz = be.z0() + (be.width() - 1) / 2;
        int[][] at = {{mx, be.z0() - 1}, {mx, be.z0() + be.width()}, {be.x0() - 1, mz}, {be.x0() + be.width(), mz}};
        int[] count = new int[4];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int y = be.floors()[0]; y <= be.top(); y++) {
            for (int s = 0; s < 4; s++) {
                p.set(at[s][0], y, at[s][1]);
                if (level.getBlockState(p).isSolidRender(level, p)) {
                    count[s]++;
                }
            }
        }
        int side = 0;
        for (int s = 1; s < 4; s++) {
            if (count[s] > count[side]) {
                side = s;
            }
        }
        be.clientPanelSide = side;
        return side;
    }

    /**
     * (client) A moving cabin: if you're on it - standing in it, walked or jumped on, or it's come up under you - your
     * feet are kept on its floor as it goes (you walk about on it as you like; jump, and you're let go until you land on it
     * again).
     */
    public static void keepOn(ElevatorCabinEntity cabin) {
        Player p = Minecraft.getInstance().player;
        if (p == null || p.isPassenger() || p.isSpectator() || p.getAbilities().flying) {
            return;
        }
        float landing = cabin.landing(), vel = cabin.velocity(0.0F);
        double dy = p.getDeltaMovement().y;
        boolean over = Math.abs(p.getX() - cabin.getX()) < cabin.half() - 0.05 && Math.abs(p.getZ() - cabin.getZ()) < cabin.half() - 0.05;
        boolean near = p.getY() > landing - 0.6F - Math.abs(vel) * 2.0F && p.getY() < landing + Math.abs(vel) + 0.25F;
        boolean jumping = dy > Math.max(vel, 0.0F) + 0.12;
        if (over && near && !jumping) {
            p.setPos(p.getX(), landing, p.getZ());
            p.setDeltaMovement(p.getDeltaMovement().x, vel, p.getDeltaMovement().z);
            p.setOnGround(true);
            p.fallDistance = 0.0F;
        }
    }

    /** Facing the panel from inside: its normal (into the cabin), and the way to your right. */
    static Vec3 normal(int side) {
        return switch (side) {
            case 1 -> new Vec3(0, 0, -1);
            case 2 -> new Vec3(1, 0, 0);
            case 3 -> new Vec3(-1, 0, 0);
            default -> new Vec3(0, 0, 1);
        };
    }

    static Vec3 right(int side) {
        return switch (side) {
            case 1 -> new Vec3(-1, 0, 0);
            case 2 -> new Vec3(0, 0, -1);
            case 3 -> new Vec3(0, 0, 1);
            default -> new Vec3(1, 0, 0);
        };
    }

    /** Which button a player's looking at (-1 none), in a cabin whose floor's top is at landing. */
    static int looking(Player player, ElevatorBaseBlockEntity be, float landing, float partialTick) {
        return (int) look(player, be, landing, partialTick)[0];
    }

    /** Which button a player's looking at (-1 none), and how far from their eyes it is. */
    static double[] look(Player player, ElevatorBaseBlockEntity be, float landing, float partialTick) {
        Layout l = layout(be);
        BlockPos b = be.getBlockPos();
        Vec3 n = normal(l.side()), r = right(l.side());
        Vec3 centre = new Vec3(be.centreX(), landing, be.centreZ());
        Vec3 p0 = centre.subtract(n.scale(out(be)));
        Vec3 eye = player.getEyePosition(partialTick), look = player.getViewVector(partialTick);
        double dn = look.dot(n);
        if (dn > -1e-4) {
            return new double[] {-1, 0};
        }
        double t = p0.subtract(eye).dot(n) / dn;
        if (t < 0.0 || t > 4.5) {
            return new double[] {-1, 0};
        }
        Vec3 hit = eye.add(look.scale(t));
        double u = hit.subtract(p0).dot(r), v = hit.y - landing;
        int count = be.floors().length;
        for (int i = 0; i < count; i++) {
            if (Math.abs(u - l.u(i)) <= l.size() / 2 + 0.01 && Math.abs(v - l.v(i)) <= l.size() / 2 + 0.01) {
                return new double[] {i, t};
            }
        }
        // (set to: the panel's backing, beside its buttons, opens the list of floors - ElevatorFloorsScreen)
        if (be.floorList()) {
            float halfW = l.cols() * (l.size() + l.gap()) / 2.0F + 0.04F;
            float bot = LOW - l.size() / 2 - 0.06F - LIST_TAB, top = l.v(count - 1) + l.size() / 2 + 0.06F;
            if (Math.abs(u) <= halfW && v >= bot && v <= top) {
                return new double[] {-2, t};
            }
        }
        return new double[] {-1, 0};
    }

    /** A click: on a floor button (yours, in the cabin you're in or by), the cabin goes there. */
    @SubscribeEvent
    public static void onClick(InputEvent.InteractionKeyMappingTriggered event) {
        if ((event.isUseItem() || event.isAttack()) && press(Minecraft.getInstance().player)) {
            event.setCanceled(true);
            event.setSwingHand(true);
        }
    }

    /** Presses the floor button the player's looking at, if they are: whether they were. */
    public static boolean press(Player player) {
        Minecraft mc = Minecraft.getInstance();
        if (player == null || mc.level == null) {
            return false;
        }
        List<ElevatorCabinEntity> cabins = mc.level.getEntitiesOfClass(ElevatorCabinEntity.class, player.getBoundingBox().inflate(3.0));
        for (ElevatorCabinEntity cabin : cabins) {
            if (!(mc.level.getBlockEntity(cabin.base()) instanceof ElevatorBaseBlockEntity be)) {
                continue;
            }
            double[] hit = look(player, be, cabin.shownLanding(1.0F), 1.0F);
            int i = (int) hit[0];
            if (i == -1) {
                continue;
            }
            // (something in front of the button - a mob, a block - is clicked instead; the wall behind it isn't)
            HitResult in = mc.hitResult;
            if (in != null && in.getType() != HitResult.Type.MISS && !(in instanceof net.minecraft.world.phys.EntityHitResult e && e.getEntity() == cabin)
                    && in.getLocation().distanceTo(player.getEyePosition()) + 0.02 < hit[1]) {
                continue;
            }
            if (i == -2) {
                ElevatorFloorsScreen.open(be.getBlockPos(), -1);
                return true;
            }
            PacketDistributor.sendToServer(new ElevatorPayload(be.getBlockPos(), ElevatorPayload.GO, i));
            player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.5F, 1.6F);
            return true;
        }
        return false;
    }

    /** The panel, drawn: its buttons (lit, blinking, looked at), and their numbers. */
    static void draw(Matrix4f m, ElevatorBaseBlockEntity be, float landingRel, float landingWorld, int at, int target, boolean moving, int accent,
                     float partialTick) {
        Layout l = layout(be);
        int n = be.floors().length;
        Minecraft mc = Minecraft.getInstance();
        int hover = mc.player != null ? looking(mc.player, be, landingWorld, partialTick) : -1;
        boolean blink = (System.currentTimeMillis() / 300) % 2 == 0;
        Vec3 nn = normal(l.side()), r = right(l.side());
        // (the panel from the base's corner: the shaft's middle, then out to its wall)
        float px = (float) (be.centreX() - be.getBlockPos().getX()) - (float) nn.x * out(be),
                pz = (float) (be.centreZ() - be.getBlockPos().getZ()) - (float) nn.z * out(be);
        int ar = (accent >> 16) & 255, ag = (accent >> 8) & 255, ab = accent & 255;
        Player me = mc.player;
        boolean list = be.floorList();
        ElevatorRenderer.drawNow(ElevatorRenderer.Types.BUTTONS, vc -> {
            // its backing (and, set to open the list of floors, a strip under the buttons for it)
            float halfW = l.cols() * (l.size() + l.gap()) / 2.0F + 0.04F;
            float bot = landingRel + LOW - l.size() / 2 - 0.06F - (list ? LIST_TAB : 0.0F), top = landingRel + l.v(n - 1) + l.size() / 2 + 0.06F;
            rect(vc, m, px, pz, nn, r, 0.0F, halfW, bot, top, 0.004F, 12, 14, 22, 200);
            rect(vc, m, px, pz, nn, r, 0.0F, halfW + 0.012F, bot - 0.012F, top + 0.012F, 0.002F, ar, ag, ab, 230);
            for (int i = 0; i < n; i++) {
                float u = l.u(i), v = landingRel + l.v(i), h = l.size() / 2;
                boolean lit = i == at && !moving, going = i == target && moving;
                boolean locked = me != null && !be.mayUse(me, i);
                int fr = locked ? 200 : ar, fg = locked ? 60 : ag, fb = locked ? 60 : ab;
                int alpha = lit ? 255 : going ? (blink ? 255 : 90) : i == hover ? 200 : 70;
                rect(vc, m, px, pz, nn, r, u, h, v - h, v + h, 0.008F, fr, fg, fb, alpha);
                if (!(lit || (going && blink))) {
                    rect(vc, m, px, pz, nn, r, u, h - 0.018F, v - h + 0.018F, v + h - 0.018F, 0.01F, 16, 18, 28, 240);
                }
            }
        });
        // their numbers
        Font font = mc.font;
        MultiBufferSource.BufferSource src = DrawNow.now(null);
        float yaw = switch (l.side()) {
            case 1 -> 180.0F;
            case 2 -> 90.0F;
            case 3 -> -90.0F;
            default -> 0.0F;
        };
        for (int i = 0; i < n; i++) {
            float u = l.u(i), v = landingRel + l.v(i);
            boolean lit = (i == at && !moving) || (i == target && moving && blink);
            PoseStack ps = new PoseStack();
            ps.last().pose().set(m);
            ps.translate(px + (float) r.x * u + (float) nn.x * 0.014F, v, pz + (float) r.z * u + (float) nn.z * 0.014F);
            ps.mulPose(Axis.YP.rotationDegrees(yaw));
            float s = l.size() * 0.55F / 8.0F;
            ps.scale(s, -s, s);
            String text = String.valueOf(i + 1);
            boolean locked = me != null && !be.mayUse(me, i);
            font.drawInBatch(text, -font.width(text) / 2.0F + 0.5F, -3.5F, lit ? 0xFF101018 : locked ? 0xFFE05050 : 0xFF000000 | accent, false, ps.last().pose(), src,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
        // over the buttons: the floor it's at (or going to, with an arrow) and its name; the one looked at, while you do
        float topV = landingRel + l.v(n - 1) + l.size() / 2 + 0.06F;
        int shown = moving ? target : at;
        String line = (moving ? (target > at ? "\u25B2 " : "\u25BC ") : "") + be.floorLabel(Math.max(0, shown)).getString();
        int lineColour = 0xFF000000 | accent;
        if (hover >= 0) {
            ElevatorBaseBlockEntity.Lock lock = be.lock(hover);
            boolean locked = me != null && !be.mayUse(me, hover);
            line = locked ? Component.translatable("screen.skyblocks.elevator.private_floor", hover + 1, lock == null ? "" : lock.ownerName()).getString()
                    : be.floorLabel(hover).getString();
            lineColour = locked ? 0xFFE05050 : 0xFFFFFFFF;
        }
        text(font, src, m, px, pz, nn, r, yaw, topV + 0.07F, line, lineColour, 0.0055F);
        if (list) {
            text(font, src, m, px, pz, nn, r, yaw, landingRel + LOW - l.size() / 2 - 0.06F - LIST_TAB / 2, Component.translatable("screen.skyblocks.elevator.list_tab").getString(),
                    0xC0FFFFFF, 0.004F);
        }
        src.endBatch();
    }

    /** A line of text on the panel's plane, centred across it, its middle at height v; s: its scale (blocks a pixel). */
    private static void text(Font font, MultiBufferSource src, Matrix4f m, float px, float pz, Vec3 nn, Vec3 r, float yaw, float v, String text,
                             int colour, float s) {
        PoseStack ps = new PoseStack();
        ps.last().pose().set(m);
        ps.translate(px + (float) nn.x * 0.014F, v, pz + (float) nn.z * 0.014F);
        ps.mulPose(Axis.YP.rotationDegrees(yaw));
        ps.scale(s, -s, s);
        font.drawInBatch(text, -font.width(text) / 2.0F, -4.0F, colour, false, ps.last().pose(), src, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    /** A rectangle on the panel's plane: centred u across, from v0 to v1 up, half-width hw, out from the panel by out. */
    private static void rect(VertexConsumer vc, Matrix4f m, float px, float pz, Vec3 n, Vec3 r, float u, float hw, float v0, float v1, float out,
                             int cr, int cg, int cb, int ca) {
        float x0 = px + (float) (r.x * (u - hw) + n.x * out), z0 = pz + (float) (r.z * (u - hw) + n.z * out);
        float x1 = px + (float) (r.x * (u + hw) + n.x * out), z1 = pz + (float) (r.z * (u + hw) + n.z * out);
        vc.addVertex(m, x0, v0, z0).setColor(cr, cg, cb, ca);
        vc.addVertex(m, x1, v0, z1).setColor(cr, cg, cb, ca);
        vc.addVertex(m, x1, v1, z1).setColor(cr, cg, cb, ca);
        vc.addVertex(m, x0, v1, z0).setColor(cr, cg, cb, ca);
    }
}
