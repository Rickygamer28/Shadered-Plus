package com.example.skyblocks.compat;

import net.minecraft.world.item.DyeColor;

/** Small things 1.21.1 has that 1.20.1 does differently (for the code ported from 1.21.1). */
public final class Compat {
    private Compat() {}

    /** A dye's colour as 0xAARRGGBB (1.21: com.example.skyblocks.compat.Compat.dyeColour(DyeColor)). */
    public static int dyeColour(DyeColor dye) {
        float[] c = dye.getTextureDiffuseColors();
        return 0xFF000000 | Math.round(c[0] * 255.0F) << 16 | Math.round(c[1] * 255.0F) << 8 | Math.round(c[2] * 255.0F);
    }

    // ---- 1.21's vertex calls (addVertex(pose, x, y, z) ...) on 1.20.1's

    /** The pose's matrix (1.21's addVertex takes the pose; 1.20.1's vertex its matrix). */
    public static org.joml.Matrix4f mat(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        return pose.pose();
    }

    public static org.joml.Matrix4f mat(org.joml.Matrix4f m) {
        return m;
    }

    /** The pose's normal matrix (1.21's setNormal takes the pose). */
    public static org.joml.Matrix3f nrm(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        return pose.normal();
    }

    public static org.joml.Matrix3f nrm(org.joml.Matrix3f m) {
        return m;
    }

    /** A builder begun on the tesselator (1.21: Tesselator.getInstance().begin(mode, format)). */
    public static com.mojang.blaze3d.vertex.BufferBuilder begin(com.mojang.blaze3d.vertex.VertexFormat.Mode mode, com.mojang.blaze3d.vertex.VertexFormat format) {
        com.mojang.blaze3d.vertex.BufferBuilder b = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        b.begin(mode, format);
        return b;
    }

    /** A builder's mesh, or null if nothing was put in it (1.21: BufferBuilder.build()). */
    @org.jetbrains.annotations.Nullable
    public static com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer build(com.mojang.blaze3d.vertex.BufferBuilder b) {
        com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer r = b.endOrDiscardIfEmpty();
        return r;
    }

    /** 1.21's FastColor.ARGB32.color(alpha, rgb). */
    public static int argb(int alpha, int rgb) {
        return alpha << 24 | rgb & 0xFFFFFF;
    }

    /** 1.21's partial tick for the frame (Minecraft.getTimer().getGameTimeDeltaPartialTick). */
    public static float partialTick() {
        return net.minecraft.client.Minecraft.getInstance().getFrameTime();
    }

    /** 1.21's ResourceLocation.tryParse with a default namespace (fromNamespaceAndPath). */
    public static net.minecraft.resources.ResourceLocation rl(String ns, String path) {
        return new net.minecraft.resources.ResourceLocation(ns, path);
    }

    /** 1.21's FastColor.ARGB32.opaque(rgb). */
    public static int opaque(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** The registries (1.21 hands them to saving and loading; 1.20.1 doesn't need them - kept for the code that passes them on). */
    public static net.minecraft.core.HolderLookup.Provider registries() {
        net.minecraft.server.MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess();
        }
        return net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient() ? ClientRegistries.get() : net.minecraft.core.RegistryAccess.EMPTY;
    }

    private static final class ClientRegistries {
        static net.minecraft.core.HolderLookup.Provider get() {
            net.minecraft.client.multiplayer.ClientLevel level = net.minecraft.client.Minecraft.getInstance().level;
            return level != null ? level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
        }
    }

    /** A copy of a pose (1.21: PoseStack.Pose.copy()). */
    public static com.mojang.blaze3d.vertex.PoseStack.Pose copyPose(com.mojang.blaze3d.vertex.PoseStack.Pose pose) {
        com.mojang.blaze3d.vertex.PoseStack ps = new com.mojang.blaze3d.vertex.PoseStack();
        ps.last().pose().set(pose.pose());
        ps.last().normal().set(pose.normal());
        return ps.last();
    }

    /** Uses up some of a stack, unless the player's in creative (1.21: ItemStack.consume). */
    public static void consume(net.minecraft.world.item.ItemStack stack, int n, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity who) {
        if (!(who instanceof net.minecraft.world.entity.player.Player p) || !p.getAbilities().instabuild) {
            stack.shrink(n);
        }
    }

    /** 1.21: ItemStack.consumeAndReturn. */
    public static net.minecraft.world.item.ItemStack consumeAndReturn(net.minecraft.world.item.ItemStack stack, int n, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity who) {
        net.minecraft.world.item.ItemStack out = stack.copyWithCount(n);
        consume(stack, n, who);
        return out;
    }

    /** Shift held (1.21: TooltipFlag.hasShiftDown) - only asked on the client. */
    public static boolean shiftDown() {
        return net.minecraftforge.fml.loading.FMLEnvironment.dist.isClient() && ClientKeys.shift();
    }

    private static final class ClientKeys {
        static boolean shift() {
            return net.minecraft.client.gui.screens.Screen.hasShiftDown();
        }
    }

    /** Draws a finished mesh with a render type's state (1.21: RenderType.draw(MeshData)). */
    public static void draw(net.minecraft.client.renderer.RenderType type, @org.jetbrains.annotations.Nullable com.mojang.blaze3d.vertex.BufferBuilder.RenderedBuffer mesh) {
        if (mesh == null) {
            return;
        }
        type.setupRenderState();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
        type.clearRenderState();
    }

    /** An armour piece's trim, or null (1.21: stack.get(DataComponents.TRIM)). */
    @org.jetbrains.annotations.Nullable
    public static net.minecraft.world.item.armortrim.ArmorTrim trim(net.minecraft.world.item.ItemStack stack) {
        if (stack.isEmpty() || !(registries() instanceof net.minecraft.core.RegistryAccess access)) {
            return null;
        }
        return net.minecraft.world.item.armortrim.ArmorTrim.getTrim(access, stack).orElse(null);
    }

    /** A pose with the camera's turn in it, as the world is drawn at a stage (1.21's stages turn the model-view instead). */
    public static com.mojang.blaze3d.vertex.PoseStack levelPose(net.minecraftforge.client.event.RenderLevelStageEvent event) {
        com.mojang.blaze3d.vertex.PoseStack pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.last().pose().set(event.getPoseStack().last().pose());
        pose.last().normal().set(event.getPoseStack().last().normal());
        return pose;
    }

    /**
     * A queued Shadered model's matrix (world coordinates) from a block entity's or entity's pose: on 1.20.1 that pose
     * starts with the camera's turn - taken back out, then moved from camera-relative to the world.
     */
    public static org.joml.Matrix4f worldModel(org.joml.Matrix4f relative) {
        net.minecraft.client.Camera cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera();
        net.minecraft.world.phys.Vec3 c = cam.getPosition();
        org.joml.Matrix4f view = new org.joml.Matrix4f().rotationX((float) Math.toRadians(cam.getXRot()))
                .rotateY((float) Math.toRadians(cam.getYRot() + 180.0F));
        return new org.joml.Matrix4f().translation((float) c.x, (float) c.y, (float) c.z).mul(view.invert()).mul(relative);
    }

    /**
     * A camera-facing turn as 1.21's (its camera's turn is half a turn round from 1.20.1's): things drawn facing the
     * camera with it show their front (on 1.20.1's turn alone their back faced the camera - culled, or mirrored).
     */
    public static org.joml.Quaternionf face(org.joml.Quaternionf cameraTurn) {
        return new org.joml.Quaternionf(cameraTurn).rotateY((float) Math.PI);
    }
}
