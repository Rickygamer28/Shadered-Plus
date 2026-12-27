package com.example.skyblocks.client;

import com.example.skyblocks.BeatLampBlock;
import com.example.skyblocks.BeatLampBlockEntity;
import com.example.skyblocks.client.tv.TvPlayers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Things that move to a screen's music: a beat lamp's light. */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.example.skyblocks.SkyBlocksMod.MOD_ID, bus = net.neoforged.fml.common.EventBusSubscriber.Bus.GAME, value = net.neoforged.api.distmarker.Dist.CLIENT)
public final class BeatRenderers {
    /** Forced beat, for the render test (no sound there). */
    public static float testBeat = -1;

    static float beat(BeatLampBlockEntity be) {
        if (testBeat >= 0) return testBeat;
        return Math.max(0, TvPlayers.beatNear(be.getBlockPos().getCenter(), 24));
    }

    /** A beat lamp's light: a soft glow in its glass, flaring with each beat. */
    public static class Lamp implements BlockEntityRenderer<BeatLampBlockEntity> {
        public Lamp(BlockEntityRendererProvider.Context context) {}

        @Override
        public void render(BeatLampBlockEntity be, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (!EntitySightCulling.inView(new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(2.0))) return; // (hidden behind walls - all of it, light and all: nothing to see)
            BlockState st = be.getBlockState();
            if (!(st.getBlock() instanceof BeatLampBlock)) return;
            int c = BeatLampBlock.COLOURS[st.getValue(BeatLampBlock.COLOUR)];
            float r = (c >> 16 & 255) / 255.0F, g = (c >> 8 & 255) / 255.0F, bl = (c & 255) / 255.0F;
            float b = beat(be);
            float t = (be.getLevel() == null ? 0 : be.getLevel().getGameTime() % 24000 + pt) / 20.0F;
            float idle = 0.25F + 0.05F * Mth.sin(t * 2.0F + be.getBlockPos().hashCode());
            float a = Math.max(idle, b);
            Matrix4f m = pose.last().pose();
            Vector3f[] cam = MachineRenderers.camera();
            VertexConsumer v = MachineRenderers.glows(buffers);
            MachineRenderers.glow(v, m, cam[0], cam[1], 0.5F, 0.5F, 0.5F, 0.32F + a * 0.35F, r, g, bl, a);
            if (b > 0.3F) {
                MachineRenderers.sprite(v, m, cam[0], cam[1], 0.5F, 0.5F, 0.5F, 1.2F + b * 1.4F, r, g, bl, (b - 0.3F) * 0.35F); // (the flare)
            }
        }
    }

    /**
     * Listening, for the beat lamps near: each beat heard (the beat rising past a flash) and how loud the music is (a
     * few times a second, when it changes) told to the server - for their redstone (BeatLampPayload).
     */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused() || BeatLampBlockEntity.CLIENT_LAMPS.isEmpty()) {
            if (mc.level == null) HEARD.clear();
            return;
        }
        net.minecraft.world.phys.Vec3 me = mc.player.position();
        long now = ++listened; // (its own count of ticks: the game's time can stand still)
        java.util.List<net.minecraft.core.BlockPos> lamps;
        synchronized (BeatLampBlockEntity.CLIENT_LAMPS) {
            lamps = new java.util.ArrayList<>(BeatLampBlockEntity.CLIENT_LAMPS);
        }
        HEARD.keySet().retainAll(lamps);
        for (net.minecraft.core.BlockPos pos : lamps) {
            if (pos.distToCenterSqr(me) > 32 * 32) continue;
            double[] h = HEARD.computeIfAbsent(pos, p -> new double[] {0, -1, -100});
            net.minecraft.world.phys.Vec3 at = pos.getCenter();
            float beat = testBeat >= 0 ? testBeat : TvPlayers.beatNear(at, 24);
            if (beat > 0.6F && h[0] <= 0.4F) {
                net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.example.skyblocks.BeatLampPayload(pos, -1));
            }
            h[0] = beat;
            if (now - (long) h[2] >= 5) { // (how loud: told when it changes, at most four times a second)
                int loud = 0;
                if (testBeat >= 0) {
                    loud = Math.round(testBeat * 15);
                } else if (beat >= 0) {
                    float[] bands = TvPlayers.bandsNear(at, 24);
                    float sum = 0;
                    for (float b : bands) sum += b;
                    loud = Math.round(Math.min(1.0F, sum / bands.length * 2.2F) * 15);
                }
                if (loud != (int) h[1]) {
                    h[1] = loud;
                    h[2] = now;
                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(new com.example.skyblocks.BeatLampPayload(pos, loud));
                }
            }
        }
    }

    /** (Each lamp near: the beat last heard, and the loudness last told.) */
    private static final java.util.Map<net.minecraft.core.BlockPos, double[]> HEARD = new java.util.HashMap<>();
    private static long listened;

    private BeatRenderers() {}
}
