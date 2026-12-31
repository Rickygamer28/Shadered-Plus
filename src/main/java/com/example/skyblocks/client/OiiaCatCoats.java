package com.example.skyblocks.client;

import com.example.skyblocks.OiiaCatCoat;
import com.example.skyblocks.SkyBlocksMod;
import com.mojang.blaze3d.platform.NativeImage;
import com.noodlegamer76.shadered.client.assimp.AssimpMaterial;
import com.noodlegamer76.shadered.client.assimp.AssimpModel;
import com.noodlegamer76.shadered.client.renderer.assimp.RenderableModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * The OIIA cat's coats, drawn (OiiaCatCoat): its tabby (textures/entity/oiia_cat_tabby.png, 2048: the model's photo
 * texture remade with real fur - tools/models/oiia_cat/retexture.py) and each other coat made from it once, when first
 * needed, off the render thread: the coat's own colour, its back a little darker, its light patches (muzzle, chest, paws)
 * and its underside lighter, as much of the tabby's stripes as it keeps (a ginger all of them, a black cat none), shaded
 * (tucked-away fur darker), then the tabby's own fine fur over it; a Siamese's points and a tuxedo's white blended in,
 * the insides of its ears pink, its eyes, nose and the inside of its mouth kept as they are. Its masks
 * (tools/models/oiia_cat/coat_masks.py, which previews every coat the same way): textures/entity/oiia_cat_coat_masks.png
 * (red: the points, green: the white, blue: kept as it is, alpha: the insides of its ears) and oiia_cat_coat_masks2.png
 * (red: its shading, green: its underside above a half / its back below, blue: its stripes, alpha: how much fur shows).
 * Drawn mipmapped, so it stays smooth far off.
 */
public final class OiiaCatCoats {
    private OiiaCatCoats() {}

    private static final ResourceLocation TABBY = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/oiia_cat_tabby.png"),
            MASKS = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/oiia_cat_coat_masks.png"),
            MASKS2 = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/oiia_cat_coat_masks2.png"),
            ICON = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/item/oiia_cat.png");
    /** Each coat's shades, dark to light (RGB, six: its icon's); a Siamese's body then its points, a tuxedo's black then its white. */
    private static final int[][] STOPS = {
            null,
            {0x4A2109, 0x86400F, 0xC2661F, 0xE59C50, 0xF6D2A0, 0xFFF1DC}, // ginger
            {0x15181D, 0x3B4048, 0x6F7782, 0xA3ACB6, 0xD3D9DF, 0xF2F4F6}, // grey
            {0x050506, 0x0E0E10, 0x1B1B1F, 0x2C2C31, 0x45454B, 0x6A6A70}, // black
            {0x8F8A84, 0xBDB8B2, 0xDCD8D2, 0xEEEBE6, 0xF8F6F3, 0xFFFFFF}, // white
            {0x5C3F28, 0x93693F, 0xC79A68, 0xE3C095, 0xF3DCBC, 0xFFF4E4}, // cream
            {0x120A06, 0x2E1A10, 0x4C2D1C, 0x6C442D, 0x8E6247, 0xB48A6C}, // chocolate
            {0x8A7764, 0xB9A68E, 0xDCCDB8, 0xECE2D3, 0xF6EFE5, 0xFFFAF2, 0x120B07, 0x24170F, 0x3A271B, 0x54392A, 0x71513E, 0x8D6C56}, // siamese
            {0x050506, 0x0E0E10, 0x1B1B1F, 0x2C2C31, 0x45454B, 0x6A6A70, 0x8F8A84, 0xBDB8B2, 0xDCD8D2, 0xEEEBE6, 0xF8F6F3, 0xFFFFFF}, // tuxedo
    };
    /**
     * Each coat (as coat_masks.py's COATS): its colour, its light patches', its underside's (RGB); how much it takes of its
     * light patches, its underside, the tabby's stripes and its fur; a sheen along its back; its back darker. A Siamese's
     * points and a tuxedo's white are coats of their own (POINTS, the white cat's), blended in.
     */
    private record Look(int body, int patch, int under, float patchK, float underK, float stripeK, float furK, float sheen, float back) {}
    private static final Look[] LOOKS = {
            null,
            new Look(0xD07C3A, 0xF4D4A8, 0xF0CC9C, 0.85F, 0.35F, 0.8F, 0.85F, 0.0F, 0.12F), // ginger
            new Look(0x6F7781, 0xACB3BC, 0x98A0AA, 0.1F, 0.3F, 0.22F, 0.95F, 1.0F, 0.12F), // grey
            new Look(0x141416, 0x1C1C20, 0x19191C, 0.05F, 0.05F, 0.05F, 0.9F, 2.2F, 0.0F), // black
            new Look(0xF4F1EA, 0xFCFBF8, 0xFAF8F4, 0.2F, 0.2F, 0.02F, 0.6F, 0.0F, 0.05F), // white
            new Look(0xE6C294, 0xF7E8D2, 0xF4E0C4, 0.4F, 0.35F, 0.4F, 0.8F, 0.0F, 0.12F), // cream
            new Look(0x5A3B2A, 0x7D5A45, 0x6C4C3A, 0.1F, 0.25F, 0.1F, 0.95F, 1.2F, 0.16F), // chocolate
            new Look(0xEFE3CE, 0xF8F1E5, 0xF6EFE3, 0.3F, 0.3F, 0.03F, 0.6F, 0.0F, 0.06F), // siamese
            null, // tuxedo: the black cat's, its white the white cat's
    };
    private static final Look POINTS = new Look(0x3A271C, 0x4A3426, 0x44301F, 0.0F, 0.0F, 0.05F, 0.85F, 0.5F, 0.0F);
    private static final int BLACK = 3, WHITE = 4, SIAMESE = 7, TUXEDO = 8;
    /** Its eyes in the texture (as coat_masks.py's EYES, of a 1024 one): centre x, y, radius. */
    private static final float[] EYES = {175.7F, 495.4F, 11.0F, 163.6F, 547.9F, 10.5F};
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[OiiaCatCoat.COUNT], ICONS = new ResourceLocation[OiiaCatCoat.COUNT];

    /** This coat's texture for the model (made the first time it's asked for: off the render thread, its colour meanwhile). */
    public static ResourceLocation texture(int coat) {
        coat = OiiaCatCoat.clamp(coat);
        if (TEXTURES[coat] == null) {
            int c = coat;
            ResourceLocation at = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "oiia_cat_coat_" + OiiaCatCoat.NAMES[coat]);
            MipTexture tex = new MipTexture();
            NativeImage hold = new NativeImage(1, 1, false); // (its colour, until it's made)
            hold.setPixelRGBA(0, 0, 0xFF000000 | abgr(c == 0 ? 0x6E6253 : STOPS[c][3]));
            tex.set(new NativeImage[] {hold});
            Minecraft.getInstance().getTextureManager().register(at, tex);
            TEXTURES[coat] = at;
            net.minecraft.Util.backgroundExecutor().execute(() -> {
                try (NativeImage tabby = read(TABBY)) {
                    NativeImage out = new NativeImage(tabby.getWidth(), tabby.getHeight(), false);
                    if (c == 0) {
                        out.copyFrom(tabby);
                    } else {
                        try (NativeImage masks = read(MASKS); NativeImage masks2 = read(MASKS2)) {
                            recolour(tabby, masks, masks2, out, c);
                        }
                    }
                    NativeImage[] levels = net.minecraft.client.renderer.texture.MipmapGenerator.generateMipLevels(new NativeImage[] {out}, 4);
                    Minecraft.getInstance().execute(() -> tex.set(levels)); // (made here; only uploaded there)
                } catch (Exception e) {
                    SkyBlocksMod.LOGGER.warn("Shadered+ OIIA cat: couldn't make its {} coat", OiiaCatCoat.NAMES[c], e);
                }
            });
        }
        return TEXTURES[coat];
    }

    /** A texture drawn mipmapped and smoothed, whatever its render type asks (a photo texture far off: no glitter). */
    private static final class MipTexture extends net.minecraft.client.renderer.texture.AbstractTexture {
        void set(NativeImage[] levels) {
            Runnable up = () -> {
                com.mojang.blaze3d.platform.TextureUtil.prepareImage(getId(), levels.length - 1, levels[0].getWidth(), levels[0].getHeight());
                for (int i = 0; i < levels.length; i++) {
                    levels[i].upload(i, 0, 0, 0, 0, levels[i].getWidth(), levels[i].getHeight(), true, false, levels.length > 1, true);
                }
                blur = mipmap = false; // (so its filter's set again, for these levels)
                super.setFilter(true, levels.length > 1);
                this.levels = levels.length;
            };
            if (com.mojang.blaze3d.systems.RenderSystem.isOnRenderThreadOrInit()) up.run();
            else com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(up::run);
        }

        private int levels = 1;

        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            super.setFilter(true, levels > 1);
        }

        @Override
        public void load(net.minecraft.server.packs.resources.ResourceManager manager) {}
    }

    /** This coat's flat icon (the item's, in inventories): the icon's fur mapped onto the coat's shades. */
    public static ResourceLocation icon(int coat) {
        coat = OiiaCatCoat.clamp(coat);
        if (coat == 0) return ICON;
        if (ICONS[coat] == null) {
            ResourceLocation at = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "oiia_cat_icon_" + OiiaCatCoat.NAMES[coat]);
            try (NativeImage icon = read(ICON)) {
                NativeImage out = new NativeImage(icon.getWidth(), icon.getHeight(), false);
                int[] s = STOPS[coat];
                for (int y = 0; y < icon.getHeight(); y++) {
                    for (int x = 0; x < icon.getWidth(); x++) {
                        int p = icon.getPixelRGBA(x, y);
                        float l = norm(lum(p));
                        out.setPixelRGBA(x, y, (p & 0xFF000000) | abgr(ramp(s, 0, l)));
                    }
                }
                Minecraft.getInstance().getTextureManager().register(at, new DynamicTexture(out));
            } catch (Exception e) {
                return ICON;
            }
            ICONS[coat] = at;
        }
        return ICONS[coat];
    }

    private static void recolour(NativeImage tabby, NativeImage masks, NativeImage masks2, NativeImage out, int coat) {
        int w = tabby.getWidth(), h = tabby.getHeight(), mw = masks.getWidth(), mh = masks.getHeight(), nw = masks2.getWidth(), nh = masks2.getHeight();
        float[] lum = new float[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) lum[y * w + x] = lum(tabby.getPixelRGBA(x, y));
        // its fur: what's left of its brightness past a few pixels; its light patches: its brightness an eighth the size, blurred, back up
        float[] mid = lum.clone();
        blur(mid, w, h, 3);
        int sw = Math.max(1, w / 8), sh = Math.max(1, h / 8);
        float[] small = new float[sw * sh];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) small[Math.min(sh - 1, y / 8) * sw + Math.min(sw - 1, x / 8)] += lum[y * w + x] / 64.0F;
        blur(small, sw, sh, 1);
        float[] c = new float[3], d = new float[3], m = new float[4], n = new float[4];
        for (int y = 0; y < h; y++) {
            float my = (y + 0.5F) * mh / h - 0.5F, ny = (y + 0.5F) * nh / h - 0.5F, sy = (y + 0.5F) / 8 - 0.5F;
            for (int x = 0; x < w; x++) {
                float mx = (x + 0.5F) * mw / w - 0.5F, nx = (x + 0.5F) * nw / w - 0.5F, sx = (x + 0.5F) / 8 - 0.5F;
                int i = y * w + x;
                sampleAll(masks, mx, my, m);
                sampleAll(masks2, nx, ny, n);
                float shade = n[0] * 0.7F + 0.4F, side = n[1], stripes = (n[2] - 0.5F) / 2.0F, fur = (lum[i] - mid[i]) * n[3];
                float under = Math.max(0.0F, side * 2 - 1), back = Math.max(0.0F, 1 - side * 2);
                float patch = smoothstep(0.5F, 0.74F, bilinear(small, sw, sh, sx, sy));
                if (coat == TUXEDO) {
                    look(LOOKS[BLACK], shade, under, back, stripes, fur, patch, c);
                    look(LOOKS[WHITE], shade, under, back, stripes, fur, patch, d);
                    blend(c, d, smoothstep(0.25F, 0.75F, m[1]));
                } else {
                    look(LOOKS[coat], shade, under, back, stripes, fur, patch, c);
                    if (coat == SIAMESE) {
                        look(POINTS, shade, under, back, stripes, fur, patch, d);
                        blend(c, d, m[0]);
                    }
                }
                // the pink insides of its ears
                float ear = m[3] * (coat == SIAMESE ? 0.35F : 0.75F);
                if (ear > 0) {
                    float g = (0.55F + 0.45F * mid[i]) * shade;
                    d[0] = 0.92F * g; d[1] = 0.66F * g; d[2] = 0.66F * g;
                    blend(c, d, ear);
                }
                int p = tabby.getPixelRGBA(x, y);
                float keep = smoothstep(0.55F, 0.95F, m[2]); // (its eyes and nose: as they are)
                for (int e = 0; e < EYES.length; e += 3) { // (its eyes: the tabby's own - its iris kept, the shading round it on the coat's colour)
                    float k = w / 1024.0F, de = (float) Math.hypot(x + 0.5F - EYES[e] * k, y + 0.5F - EYES[e + 1] * k) / (EYES[e + 2] * k);
                    if (de < 1.7F) {
                        float rec = Math.max(0.15F, Math.min(1.15F, lum[i] / Math.max(0.05F, bilinear(small, sw, sh, sx, sy))));
                        float g = 1 + (rec - 1) * (1 - smoothstep(1.25F, 1.7F, de));
                        for (int j = 0; j < 3; j++) c[j] *= g;
                        keep = 1 - smoothstep(0.94F, 1.02F, de);
                    }
                }
                if (keep > 0) {
                    d[0] = (p & 0xFF) / 255.0F; d[1] = (p >> 8 & 0xFF) / 255.0F; d[2] = (p >> 16 & 0xFF) / 255.0F;
                    blend(c, d, keep);
                }
                out.setPixelRGBA(x, y, 0xFF000000 | abgr(rgb(c[0], c[1], c[2]))); // (as packed: ABGR - red lowest)
            }
        }
    }

    /** One coat's colour here (into c, RGB 0-1), as coat_masks.py's preview makes it. */
    private static void look(Look k, float shade, float under, float back, float stripes, float fur, float patch, float[] c) {
        float dark = 1 - k.back() * back, st = 1 + stripes * k.stripeK() * 3.0F, fk = 1 + fur * k.furK() * 2.6F, lift = Math.max(0.0F, fur) * k.furK() * 0.5F;
        float sheen = k.sheen() * 0.08F * back * shade * shade * shade;
        for (int j = 0; j < 3; j++) {
            int sh = 16 - 8 * j;
            float v = (k.body() >> sh & 255) / 255.0F * dark;
            v += ((k.patch() >> sh & 255) / 255.0F - v) * patch * k.patchK();
            v *= st;
            v += ((k.under() >> sh & 255) / 255.0F - v) * under * k.underK();
            v *= shade * fk;
            v += lift * (1 - v) + sheen;
            c[j] = v;
        }
    }

    private static void blend(float[] c, float[] d, float k) {
        for (int j = 0; j < 3; j++) c[j] += (d[j] - c[j]) * k;
    }

    /** Along six colours (from stops[from]). */
    private static int ramp(int[] stops, int from, float l) {
        float f = Math.max(0.0F, Math.min(1.0F, l)) * 5.0F;
        int i = Math.min(4, (int) f);
        return mix(stops[from + i], stops[from + i + 1], f - i);
    }

    private static final float LO = 0.08F, HI = 0.62F;

    /** A box blur, three times (about a Gaussian), radius r, in place. */
    private static void blur(float[] a, int w, int h, int r) {
        float[] t = new float[a.length];
        for (int pass = 0; pass < 3; pass++) {
            for (int y = 0; y < h; y++) { // (along rows, into t)
                float sum = 0;
                for (int x = -r; x <= r; x++) sum += a[y * w + Math.max(0, Math.min(w - 1, x))];
                for (int x = 0; x < w; x++) {
                    t[y * w + x] = sum / (2 * r + 1);
                    sum += a[y * w + Math.min(w - 1, x + r + 1)] - a[y * w + Math.max(0, x - r)];
                }
            }
            for (int x = 0; x < w; x++) { // (down columns, back)
                float sum = 0;
                for (int y = -r; y <= r; y++) sum += t[Math.max(0, Math.min(h - 1, y)) * w + x];
                for (int y = 0; y < h; y++) {
                    a[y * w + x] = sum / (2 * r + 1);
                    sum += t[Math.min(h - 1, y + r + 1) * w + x] - t[Math.max(0, y - r) * w + x];
                }
            }
        }
    }

    private static float bilinear(float[] a, int w, int h, float x, float y) {
        x = Math.max(0, Math.min(w - 1.001F, x));
        y = Math.max(0, Math.min(h - 1.001F, y));
        int x0 = (int) x, y0 = (int) y;
        float fx = x - x0, fy = y - y0;
        int x1 = Math.min(w - 1, x0 + 1), y1 = Math.min(h - 1, y0 + 1);
        return (a[y0 * w + x0] * (1 - fx) + a[y0 * w + x1] * fx) * (1 - fy) + (a[y1 * w + x0] * (1 - fx) + a[y1 * w + x1] * fx) * fy;
    }

    private static float smoothstep(float e0, float e1, float x) {
        float t = Math.max(0.0F, Math.min(1.0F, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static int rgb(float r, float g, float b) {
        return (int) (Math.max(0, Math.min(1, r)) * 255) << 16 | (int) (Math.max(0, Math.min(1, g)) * 255) << 8 | (int) (Math.max(0, Math.min(1, b)) * 255);
    }

    private static NativeImage read(ResourceLocation at) throws java.io.IOException {
        try (var in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        }
    }

    /** All four of a mask's channels (red, green, blue, alpha: 0-1) at (x, y), between its pixels, into out. */
    private static void sampleAll(NativeImage m, float x, float y, float[] out) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        int a = px(m, x0, y0), b = px(m, x0 + 1, y0), c = px(m, x0, y0 + 1), d = px(m, x0 + 1, y0 + 1);
        for (int j = 0; j < 4; j++) {
            int sh = 8 * j;
            out[j] = (((a >>> sh & 255) * (1 - fx) + (b >>> sh & 255) * fx) * (1 - fy) + ((c >>> sh & 255) * (1 - fx) + (d >>> sh & 255) * fx) * fy) / 255.0F;
        }
    }

    private static int px(NativeImage m, int x, int y) {
        return m.getPixelRGBA(Math.max(0, Math.min(m.getWidth() - 1, x)), Math.max(0, Math.min(m.getHeight() - 1, y)));
    }

    /** Brightness (0-1) of a packed pixel (ABGR). */
    private static float lum(int p) {
        return (0.299F * (p & 0xFF) + 0.587F * (p >> 8 & 0xFF) + 0.114F * (p >> 16 & 0xFF)) / 255.0F;
    }

    private static float norm(float l) {
        return Math.max(0.0F, Math.min(1.0F, (l - LO) / (HI - LO)));
    }

    /** Along three shades (RGB): dark at 0, the middle at a half, light at 1. */
    private static int shade(int a, int b, int c, float l) {
        return l < 0.5F ? mix(a, b, l * 2) : mix(b, c, l * 2 - 1);
    }

    private static int mix(int a, int b, float k) {
        k = Math.max(0.0F, Math.min(1.0F, k));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * k), g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * k),
                bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * k);
        return r << 16 | g << 8 | bl;
    }

    /** RGB to the image's order (ABGR, no alpha). */
    private static int abgr(int rgb) {
        return (rgb >> 16 & 255) | (rgb & 0xFF00) | (rgb & 255) << 16;
    }

    // ---- the models (the standing cat, the loaf) in a coat: the same meshes, its texture swapped ----

    /** (Each model part's copy in each coat: one per coat, shared - cats of a coat drawn together as before.) */
    private static final java.util.Map<AssimpModel, AssimpModel[]> PARTS = new java.util.IdentityHashMap<>();

    /** After a resource reload: the models' parts are new. */
    public static void forget() {
        PARTS.clear();
    }

    /** The model at this location in this coat - a fresh renderable, as OiiaCatModel.create; null while it isn't loaded. */
    @Nullable
    public static RenderableModel model(ResourceLocation location, int coat) {
        RenderableModel plain = OiiaCatModel.create(location);
        if (plain == null) return null;
        int c = OiiaCatCoat.clamp(coat);
        RenderableModel out = new RenderableModel();
        for (AssimpModel part : plain.getModel()) {
            AssimpModel[] coats = PARTS.computeIfAbsent(part, k -> new AssimpModel[OiiaCatCoat.COUNT]);
            AssimpModel dressed = coats[c];
            if (dressed == null) {
                AssimpMaterial was = part.getMaterial(), m = new AssimpMaterial();
                m.setDiffuseTexture(texture(c));
                m.setColor(was.red(), was.green(), was.blue(), was.alpha());
                m.setTransparent(was.useAlpha());
                m.setBlendMode(was.getBlendMode());
                m.setSpecularTexture(was.getSpecularTexture());
                m.setNormalTexture(was.getNormalTexture());
                m.setEmissiveTexture(was.getEmissiveTexture());
                dressed = new AssimpModel(part.getVertexBuffer(), m);
                dressed.instances = part.instances; // (where the mesh sits in the model: the same)
                coats[c] = dressed;
            }
            out.add(dressed);
        }
        return out;
    }
}
