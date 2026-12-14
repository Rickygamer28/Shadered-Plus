package com.example.skyblocks.compat;

import com.mojang.blaze3d.vertex.BufferVertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 1.21's vertex calls on 1.20.1 ({@code V.of(consumer).addVertex(...).setColor(...)...endVertex()}): 1.21 takes a
 * vertex's parts in any order, 1.20.1's buffers only in their format's order - so the parts are gathered here and put
 * in, in the order the buffer wants them (asked of it, for a buffer builder; the usual order otherwise).
 */
public final class V {
    private static final ThreadLocal<V> CURRENT = ThreadLocal.withInitial(V::new);

    private VertexConsumer c;
    private float x, y, z;
    private int r, g, b, a;
    private boolean color;
    private float u, v;
    private boolean uv;
    private int ou, ov;
    private boolean overlay;
    private int lu, lv;
    private boolean light;
    private float nx, ny, nz;
    private boolean normal;

    private V() {}

    public static V of(VertexConsumer consumer) {
        V w = CURRENT.get();
        w.c = consumer;
        w.color = w.uv = w.overlay = w.light = w.normal = false;
        return w;
    }

    // ---- position

    public V addVertex(float px, float py, float pz) {
        x = px;
        y = py;
        z = pz;
        return this;
    }

    public V addVertex(double px, double py, double pz) {
        return addVertex((float) px, (float) py, (float) pz);
    }

    public V addVertex(Vector3f p) {
        return addVertex(p.x(), p.y(), p.z());
    }

    public V addVertex(Matrix4f m, float px, float py, float pz) {
        float tx = m.m00() * px + m.m10() * py + m.m20() * pz + m.m30();
        float ty = m.m01() * px + m.m11() * py + m.m21() * pz + m.m31();
        float tz = m.m02() * px + m.m12() * py + m.m22() * pz + m.m32();
        return addVertex(tx, ty, tz);
    }

    public V addVertex(PoseStack.Pose pose, float px, float py, float pz) {
        return addVertex(pose.pose(), px, py, pz);
    }

    public V addVertex(PoseStack.Pose pose, Vector3f p) {
        return addVertex(pose.pose(), p.x(), p.y(), p.z());
    }

    public V addVertex(Matrix4f m, Vector3f p) {
        return addVertex(m, p.x(), p.y(), p.z());
    }

    /** 1.21's all-at-once vertex. */
    public V addVertex(float px, float py, float pz, int argb, float tu, float tv, int packedOverlay, int packedLight, float nxx, float nyy, float nzz) {
        addVertex(px, py, pz);
        setColor(argb);
        setUv(tu, tv);
        setOverlay(packedOverlay);
        setLight(packedLight);
        return setNormal(nxx, nyy, nzz);
    }

    // ---- its parts

    public V setColor(int cr, int cg, int cb, int ca) {
        r = cr;
        g = cg;
        b = cb;
        a = ca;
        color = true;
        return this;
    }

    public V setColor(float cr, float cg, float cb, float ca) {
        return setColor((int) (cr * 255.0F), (int) (cg * 255.0F), (int) (cb * 255.0F), (int) (ca * 255.0F));
    }

    public V setColor(int argb) {
        return setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    public V setWhiteAlpha(int alpha) {
        return setColor(255, 255, 255, alpha);
    }

    public V setUv(float tu, float tv) {
        u = tu;
        v = tv;
        uv = true;
        return this;
    }

    public V setUv1(int a1, int b1) {
        ou = a1;
        ov = b1;
        overlay = true;
        return this;
    }

    public V setOverlay(int packed) {
        return setUv1(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    public V setUv2(int a2, int b2) {
        lu = a2;
        lv = b2;
        light = true;
        return this;
    }

    public V setLight(int packed) {
        return setUv2(packed & 0xFFFF, packed >> 16 & 0xFFFF);
    }

    public V setNormal(float x1, float y1, float z1) {
        nx = x1;
        ny = y1;
        nz = z1;
        normal = true;
        return this;
    }

    public V setNormal(Matrix3f m, float x1, float y1, float z1) {
        Vector3f n = m.transform(new Vector3f(x1, y1, z1));
        float len = n.length();
        if (len > 1.0e-6F) {
            n.div(len);
        }
        return setNormal(n.x(), n.y(), n.z());
    }

    public V setNormal(PoseStack.Pose pose, float x1, float y1, float z1) {
        return setNormal(pose.normal(), x1, y1, z1);
    }

    public V setNormal(PoseStack.Pose pose, Vector3f n) {
        return setNormal(pose.normal(), n.x(), n.y(), n.z());
    }

    // ---- into the buffer

    public VertexConsumer endVertex() {
        VertexConsumer out = c;
        out.vertex(x, y, z);
        com.mojang.blaze3d.vertex.VertexFormat format = formatOf(out);
        if (format != null) {
            // (the buffer's own order)
            var elements = format.getElements();
            for (int i = 1; i < elements.size(); i++) {
                VertexFormatElement e = elements.get(i);
                if (e.getUsage() != VertexFormatElement.Usage.PADDING) {
                    put(out, e);
                }
            }
        } else {
            if (color) out.color(r, g, b, a);
            if (uv) out.uv(u, v);
            if (overlay) out.overlayCoords(ou, ov);
            if (light) out.uv2(lu, lv);
            if (normal) out.normal(nx, ny, nz);
        }
        out.endVertex();
        c = null;
        return out;
    }

    /** The format of the buffer it ends up in (through our own pass-on consumers), if it's a buffer builder. */
    @org.jetbrains.annotations.Nullable
    private static com.mojang.blaze3d.vertex.VertexFormat formatOf(VertexConsumer out) {
        VertexConsumer t = out;
        for (int i = 0; i < 8 && t instanceof VertexConsumer121 w && w.inner121() != null; i++) {
            t = w.inner121();
        }
        if (t instanceof com.mojang.blaze3d.vertex.BufferBuilder bb) {
            try {
                return ((com.example.skyblocks.mixin.BufferBuilderFormatAccessor) bb).skyblocks$format();
            } catch (ClassCastException | LinkageError e) {
                return null;
            }
        }
        return null;
    }

    private boolean put(VertexConsumer out, VertexFormatElement e) {
        switch (e.getUsage()) {
            case COLOR -> {
                if (color) out.color(r, g, b, a);
                else out.color(255, 255, 255, 255);
                return true;
            }
            case UV -> {
                switch (e.getIndex()) {
                    case 0 -> out.uv(u, v);
                    case 1 -> out.overlayCoords(ou, ov);
                    case 2 -> out.uv2(lu, lv);
                    default -> {
                        return false;
                    }
                }
                return true;
            }
            case NORMAL -> {
                out.normal(nx, ny, nz);
                return true;
            }
            default -> {
                return false;
            }
        }
    }
}
