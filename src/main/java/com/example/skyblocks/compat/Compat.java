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
}
