package com.example.skyblocks.client;

import com.example.skyblocks.GalaxyProjectorBlock;
import com.example.skyblocks.GalaxyProjectorBlockEntity;
import com.example.skyblocks.SkyBlocksMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The render test's galaxy projector spots (RenderTest): its new skies (the real night sky, a meteor shower, aurora waves,
 * a spiral galaxy, a nebula drift); a constellation looked at (its name under the crosshair); its screen.
 */
final class GalaxyTest {
    private GalaxyTest() {}

    static final BlockPos PROJECTOR = new BlockPos(14, -59, 6);
    private static String mode = "";
    private static int sky;

    static String setup(Minecraft mc, String where) {
        if (mc.screen instanceof GalaxyProjectorScreen) {
            mc.setScreen(null);
        }
        mode = "";
        String[] w = where.split(" ");
        if (!w[0].equals("galaxy") && !w[0].equals("galaxyhover") && !w[0].equals("galaxyui")) {
            return where;
        }
        mode = w[0];
        int skip = 1;
        sky = 1;
        if (mode.equals("galaxy")) {
            sky = Integer.parseInt(w[1]);
            skip = 2;
        }
        MinecraftServer server = mc.getSingleplayerServer();
        if (server != null) {
            int s = sky;
            server.execute(() -> {
                var lvl = server.overworld();
                BlockState st = lvl.getBlockState(PROJECTOR);
                if (st.getBlock() instanceof GalaxyProjectorBlock) {
                    lvl.setBlock(PROJECTOR, st.setValue(GalaxyProjectorBlock.MODE, s).setValue(GalaxyProjectorBlock.LIT, true), Block.UPDATE_ALL);
                }
            });
        }
        mc.options.hideGui = !mode.equals("galaxyhover") && !mode.equals("galaxyui");
        return String.join(" ", java.util.Arrays.copyOfRange(w, skip, w.length));
    }

    static void tick(Minecraft mc, int ticks, int spot) {
        if (mode.isEmpty() || mc.player == null || mc.level == null) {
            return;
        }
        if (mode.equals("galaxyui") && ticks == 20) {
            GalaxyProjectorScreen.open(PROJECTOR);
        }
        if (mode.equals("galaxyhover") && ticks >= 30) {
            // (looking at where the first constellation falls on the room's walls, from the projector's lens)
            Vec3 lens = new Vec3(PROJECTOR.getX() + 0.5, PROJECTOR.getY() + 0.45, PROJECTOR.getZ() + 0.5);
            Vec3 d = GalaxySky.middleNow(0, sky, (float) LavaLampRenderer.seconds(), mc.level.getTimeOfDay(1.0F));
            var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(lens.add(d.scale(0.6)), lens.add(d.scale(8.0)),
                    net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            Vec3 at = hit.getLocation().subtract(d.scale(0.01));
            Vec3 eye = mc.player.getEyePosition();
            Vec3 look = at.subtract(eye);
            float yaw = (float) (Math.toDegrees(Math.atan2(look.z, look.x)) - 90.0);
            float pitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z)));
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
            if (ticks == 99) {
                SkyBlocksMod.LOGGER.info("Shadered+ render test: galaxy constellation at {}: looked at {} (lit {})", spot, GalaxySky.hoveredFor(PROJECTOR),
                        mc.level.getBlockEntity(PROJECTOR) instanceof GalaxyProjectorBlockEntity be && be.constellations());
            }
        }
    }
}
