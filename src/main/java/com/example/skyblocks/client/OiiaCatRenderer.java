package com.example.skyblocks.client;

import com.example.skyblocks.OiiaCatBlockEntity;
import com.example.skyblocks.client.island.IslandRendering;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import com.mojang.math.Axis;
import com.noodlegamer76.shadered.client.renderer.assimp.AssimpRenderer;
import com.noodlegamer76.shadered.client.renderer.assimp.RenderableModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;

/**
 * Same approach as Shadered's MaxwellRenderer: hands the model, with its world matrix, to Shadered's model renderer.
 * Draws the small cat and the big cat (from the big cat's bottom-centre block, at the cube's size).
 */
public class OiiaCatRenderer implements BlockEntityRenderer<OiiaCatBlockEntity> {

    /** Cats inside Sky Islands farther than this (blocks) aren't drawn. */
    private static final float ISLAND_CAT_DISTANCE = 40.0F;

    public OiiaCatRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(OiiaCatBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        int size = be.size();
        if (size <= 0) {
            return; // big cat whose size hasn't reached this client yet
        }
        // (in the world - not a Sky Island's copy - and hidden behind walls: nothing to see)
        if (!IslandRendering.inIsland && !IslandRendering.inWindow && !IslandRendering.collectCats && !IslandRendering.directCats
                && !EntitySightCulling.inView(size > 1 ? com.example.skyblocks.BigOiiaCatBlock.catBox(be.getBlockPos(), size).inflate(0.5)
                : new net.minecraft.world.phys.AABB(be.getBlockPos()).inflate(0.5).expandTowards(0, 0.5, 0))) {
            return;
        }
        boolean powered = be.powered();
        // (set to dance: spinning while music plays near, faster on its louder beats)
        if (be.dance()) MusicReactor.tick();
        boolean dancing = !powered && be.dance() && be.getLevel() != null && (MusicReactor.music() > 0.05F || GroupEightTest.music());
        powered |= dancing;
        double center = be.centerOffset();
        // on a spin pad: down on its plate (the pad's a quarter of a block high), spinning as fast as the pad turns
        com.example.skyblocks.SpinPadBlockEntity pad = be.getLevel() == null || IslandRendering.inIsland || be.size() != 1 ? null
                : com.example.skyblocks.SpinPadBlockEntity.at(be.getLevel(), be.getBlockPos().below());
        boolean padSpin = pad != null && pad.clientSpeed > 0.02F;
        powered |= padSpin;

        // Without a signal: the standing cat. With a signal: the loaf pose, spinning (like the original animation).
        if (!(be.clientModel instanceof RenderableModel)) {
            be.clientModel = OiiaCatCoats.model(OiiaCatModel.MODEL, be.coat());
        }
        if (!(be.clientSpinModel instanceof RenderableModel)) {
            be.clientSpinModel = OiiaCatCoats.model(OiiaCatModel.SPIN_MODEL, be.coat());
        }
        // Inside a Sky Island a fresh model each time: the same cat can be drawn twice in a frame (the real one and the
        // scanner preview's copy), and a queued model is drawn with the matrix it has last.
        Object chosen = IslandRendering.inIsland
                ? OiiaCatCoats.model(powered ? OiiaCatModel.SPIN_MODEL : OiiaCatModel.MODEL, be.coat())
                : powered ? be.clientSpinModel : be.clientModel;
        if (!(chosen instanceof RenderableModel model)) {
            return; // Shadered hasn't loaded the model (yet)
        }

        // Start from the pose this renderer was given (camera-relative), so copies inside Sky Islands are drawn in
        // the miniature, at its size, rather than at their stored world position.
        PoseStack pose = new PoseStack();
        pose.last().pose().set(poseStack.last().pose());
        pose.last().normal().set(poseStack.last().normal());
        pose.translate(center, pad != null ? -0.75F : 0.0F, center);
        if (pad != null) {
            pose.mulPose(Axis.YP.rotationDegrees(-pad.turn(partialTick))); // (turning with the plate, the same way)
        }
        pose.mulPose(Axis.YP.rotationDegrees(yaw(be.facing())));
        float scale = OiiaCatModel.SCALE * size;
        pose.scale(scale, scale, scale);
        pose.translate(0, OiiaCatModel.FEET, 0);

        // Spin only while powered by redstone, starting from the first frame each time the signal turns on.
        float seconds = 0;
        if (padSpin) {
            seconds = 0; // (sat still on the plate, the plate turning it: slowly at first, faster and faster)
        } else if (dancing) {
            long nowNs = System.nanoTime();
            float dt = be.danceAt == 0 ? 0 : Math.min(0.1F, (nowNs - be.danceAt) / 1.0e9F);
            be.danceAt = nowNs;
            float beat = GroupEightTest.music() ? 0.6F : MusicReactor.bass();
            be.danceSeconds += dt * be.pace() * (0.45F + 1.4F * beat);
            seconds = be.danceSeconds;
            be.animationStart = -1;
        } else if (powered && be.getLevel() != null) {
            long now = be.getLevel().getGameTime();
            if (be.animationStart < 0) {
                be.animationStart = now;
            }
            seconds = (now - be.animationStart + partialTick) / 20.0F * be.pace(); // (its pace: a clock's)
        } else {
            be.animationStart = -1;
        }
        if (!dancing) {
            be.danceSeconds = 0;
            be.danceAt = 0;
        }
        float offsetY = OiiaCatModel.animate(pose, seconds); // 0 = the first frame = standing still

        Matrix4f relative = new Matrix4f(pose.last().pose());
        // a cat in a Sky Island far away is a few pixels: not worth drawing the full model
        if (IslandRendering.inIsland && relative.getTranslation(new org.joml.Vector3f()).lengthSquared() > ISLAND_CAT_DISTANCE * ISLAND_CAT_DISTANCE) {
            return;
        }
        if (IslandRendering.directCats) {
            // An island item: drawn now. Shadered's shader puts its camera turn (ViewMat) after the model matrix, so
            // take that turn back out of the full pose (the view's own matrix, if any, times this pose).
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            Matrix4f viewTurn = new Matrix4f().rotationX(cam.getXRot() * Mth.DEG_TO_RAD).rotateY((cam.getYRot() + 180.0F) * Mth.DEG_TO_RAD);
            model.modelMatrix = viewTurn.invert().mul(new Matrix4f(RenderSystem.getModelViewMatrix()).mul(relative));
            AssimpRenderer.getInstance().renderDirect(model, null, false);
            renderShadow(be, poseStack, buffer, powered ? Math.max(0, (OiiaCatModel.SPIN_BOTTOM + offsetY) * scale) : 0, size, (float) center);
            return;
        }
        // Shadered's model renderer works in world coordinates (like MaxwellRenderer) - its matrix kept (a Sky Island's fresh model: its own)
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Matrix4f into = !IslandRendering.inIsland && !IslandRendering.inWindow && !IslandRendering.collectCats && model.modelMatrix != null ? model.modelMatrix : new Matrix4f();
        model.modelMatrix = into.translation((float) camera.x, (float) camera.y, (float) camera.z).mul(relative);
        if (IslandRendering.inWindow || IslandRendering.collectCats) {
            // inside an Island Painting: drawn while the window is open, all of the painting's cats in one batch
            // (a Sky Island with a shader pack: drawn through client/iris/IrisIslandTarget when the island is done)
            IslandCatBatch.add(model);
        } else {
            AssimpRenderer.getInstance().addModel(model);
        }

        // How high the cat's lowest point is above the floor, in blocks (the loaf floats and bobs while spinning).
        float lift = powered ? (OiiaCatModel.SPIN_BOTTOM + offsetY) * scale : 0;
        renderShadow(be, poseStack, buffer, Math.max(0, lift), size, (float) center);
    }

    private static final ResourceLocation SHADOW = ResourceLocation.withDefaultNamespace("textures/misc/shadow.png");
    private static final RenderType SHADOW_TYPE = RenderType.entityShadow(SHADOW);
    /** Same size as a cat's (ocelot's) entity shadow. */
    private static final float SHADOW_RADIUS = 0.4F;

    /**
     * A round shadow on the floor under the cat, drawn the same way Minecraft draws entity shadows (same texture,
     * render type and vertex values). Fainter the higher the cat floats; off when "Entity Shadows" is off or there
     * is no solid floor.
     */
    private static void renderShadow(OiiaCatBlockEntity be, PoseStack poseStack, MultiBufferSource buffer, float lift,
                                     float size, float center) {
        Minecraft mc = Minecraft.getInstance();
        Level level = be.getLevel();
        if (level == null || !mc.options.entityShadows().get()) {
            return;
        }
        BlockPos below = be.getBlockPos().below();
        // (a copy inside a Sky Island has no real floor under its stored position: it always gets its shadow)
        if (!IslandRendering.inIsland && !level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            return;
        }
        float alpha = 0.5F * Math.max(0, 1 - lift / size * 2.0F);
        if (alpha <= 0.01F) {
            return;
        }
        VertexConsumer consumer = buffer.getBuffer(SHADOW_TYPE);
        PoseStack.Pose last = poseStack.last();
        float y = 0.002F; // just above the floor (the bottom of our block)
        float r = SHADOW_RADIUS * size;
        shadowVertex(consumer, last, center - r, y, center - r, 0, 0, alpha);
        shadowVertex(consumer, last, center - r, y, center + r, 0, 1, alpha);
        shadowVertex(consumer, last, center + r, y, center + r, 1, 1, alpha);
        shadowVertex(consumer, last, center + r, y, center - r, 1, 0, alpha);
    }

    private static void shadowVertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z,
                                     float u, float v, float alpha) {
        consumer.addVertex(pose, x, y, z)
                .setColor(1.0F, 1.0F, 1.0F, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    /** The model faces +Z (south); turn it to face the block's FACING. */
    static float yaw(Direction facing) {
        return switch (facing) {
            case NORTH -> 180.0F;
            case EAST -> 90.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        };
    }

    @Override
    public AABB getRenderBoundingBox(OiiaCatBlockEntity be) {
        int size = Math.max(1, be.size());
        BlockPos pos = be.getBlockPos();
        double c = be.centerOffset();
        // around the cat's feet, reaching up and out past the cat (the spinning tail sticks out)
        return new AABB(pos.getX() + c, pos.getY(), pos.getZ() + c, pos.getX() + c, pos.getY() + size, pos.getZ() + c)
                .inflate(1.5 * size);
    }

    /** Big cats can be seen from further away than block entities usually are. */
    @Override
    public int getViewDistance() {
        return 256;
    }
}
