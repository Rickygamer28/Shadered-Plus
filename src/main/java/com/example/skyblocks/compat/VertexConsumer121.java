package com.example.skyblocks.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * A vertex consumer written the 1.21 way (addVertex, setColor, ...) on 1.20.1's: 1.20.1's calls are passed to the
 * 1.21 ones (and endVertex is a hook - 1.21's consumers take a vertex as done when the next one starts).
 */
public interface VertexConsumer121 extends VertexConsumer {
    VertexConsumer addVertex(float x, float y, float z);

    VertexConsumer setColor(int r, int g, int b, int a);

    VertexConsumer setUv(float u, float v);

    VertexConsumer setUv1(int u, int v);

    VertexConsumer setUv2(int u, int v);

    VertexConsumer setNormal(float x, float y, float z);

    default VertexConsumer setColor(int argb) {
        return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    default VertexConsumer setColor(float r, float g, float b, float a) {
        return setColor((int) (r * 255.0F), (int) (g * 255.0F), (int) (b * 255.0F), (int) (a * 255.0F));
    }

    default VertexConsumer setLight(int packed) {
        return setUv2(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    default VertexConsumer setOverlay(int packed) {
        return setUv1(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    default VertexConsumer addVertex(PoseStack.Pose pose, float x, float y, float z) {
        org.joml.Vector4f v = pose.pose().transform(new org.joml.Vector4f(x, y, z, 1.0F));
        return addVertex(v.x(), v.y(), v.z());
    }

    default VertexConsumer setNormal(PoseStack.Pose pose, float x, float y, float z) {
        org.joml.Vector3f n = pose.normal().transform(new org.joml.Vector3f(x, y, z));
        return setNormal(n.x(), n.y(), n.z());
    }

    /** What it passes everything on to, if it does (compat/V puts parts in that buffer's order); null if not. */
    default VertexConsumer inner121() {
        return null;
    }

    /** (1.20.1: a vertex is done - for consumers that want to know) */
    default void vertexDone() {
    }

    @Override
    default VertexConsumer vertex(double x, double y, double z) {
        return addVertex((float) x, (float) y, (float) z);
    }

    @Override
    default VertexConsumer color(int r, int g, int b, int a) {
        return setColor(r, g, b, a);
    }

    @Override
    default VertexConsumer uv(float u, float v) {
        return setUv(u, v);
    }

    @Override
    default VertexConsumer overlayCoords(int u, int v) {
        return setUv1(u, v);
    }

    @Override
    default VertexConsumer uv2(int u, int v) {
        return setUv2(u, v);
    }

    @Override
    default VertexConsumer normal(float x, float y, float z) {
        return setNormal(x, y, z);
    }

    @Override
    default void endVertex() {
        vertexDone();
    }

    @Override
    default void defaultColor(int r, int g, int b, int a) {
    }

    @Override
    default void unsetDefaultColor() {
    }
}
