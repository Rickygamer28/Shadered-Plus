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
 * The OIIA cat's coats, drawn (OiiaCatCoat): its tabby (textures/entity/oiia_cat_tabby.png - the model's own photo
 * texture, its fur crisper, warmer brown, its eyes amber with a catchlight: tools/models/oiia_cat) and each recolour
 * made from it once, when first needed - its fur mapped by brightness onto the coat's shades (its stripes and fur kept),
 * the patterned ones through their masks (textures/entity/oiia_cat_coat_masks.png - red: a Siamese's points, green: a
 * tuxedo's white, blue: the eyes and nose, kept as they are; measured from the model's skeleton).
 */
public final class OiiaCatCoats {
    private OiiaCatCoats() {}

    private static final ResourceLocation TABBY = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/oiia_cat_tabby.png"),
            MASKS = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/entity/oiia_cat_coat_masks.png"),
            ICON = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "textures/item/oiia_cat.png");
    /** Each coat's shades, dark to light (RGB): a plain coat's; a Siamese's body then its points; a tuxedo's black then its white. */
    private static final int[][] SHADES = {
            null,
            {0x3F1A08, 0xB35C22, 0xF0C08F}, // ginger
            {0x24272D, 0x6B7480, 0xCFD5DC}, // grey
            {0x0C0C0F, 0x26262B, 0x57565C}, // black
            {0x9A948E, 0xE2DDD6, 0xFFFFFF}, // white
            {0x7A5A3E, 0xD8B48A, 0xF9EBD3}, // cream
            {0x22140D, 0x5E3B28, 0xA9856C}, // chocolate
            {0xB9A58C, 0xEADFCF, 0xFBF6EE, 0x2A1A12, 0x4E3426, 0x7D5D48}, // siamese
            {0x0C0C0F, 0x26262B, 0x57565C, 0xB8B2AC, 0xECEBE8, 0xFFFFFF}, // tuxedo
    };
    private static final float LO = 0.08F, HI = 0.62F;
    private static final ResourceLocation[] TEXTURES = new ResourceLocation[OiiaCatCoat.COUNT], ICONS = new ResourceLocation[OiiaCatCoat.COUNT];

    /** This coat's texture for the model (made the first time it's asked for). */
    public static ResourceLocation texture(int coat) {
        coat = OiiaCatCoat.clamp(coat);
        if (TEXTURES[coat] == null) {
            ResourceLocation at = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "oiia_cat_coat_" + OiiaCatCoat.NAMES[coat]);
            try (NativeImage tabby = read(TABBY)) {
                NativeImage out = new NativeImage(tabby.getWidth(), tabby.getHeight(), false);
                if (coat == 0) {
                    out.copyFrom(tabby);
                } else {
                    try (NativeImage masks = read(MASKS)) {
                        recolour(tabby, masks, out, coat);
                    }
                }
                Minecraft.getInstance().getTextureManager().register(at, new DynamicTexture(out));
            } catch (Exception e) {
                SkyBlocksMod.LOGGER.warn("Shadered+ OIIA cat: couldn't make its {} coat", OiiaCatCoat.NAMES[coat], e);
                return TABBY;
            }
            TEXTURES[coat] = at;
        }
        return TEXTURES[coat];
    }

    /** This coat's flat icon (the item's, in inventories): the icon's fur mapped onto the coat's shades. */
    public static ResourceLocation icon(int coat) {
        coat = OiiaCatCoat.clamp(coat);
        if (coat == 0) return ICON;
        if (ICONS[coat] == null) {
            ResourceLocation at = ResourceLocation.fromNamespaceAndPath(SkyBlocksMod.MOD_ID, "oiia_cat_icon_" + OiiaCatCoat.NAMES[coat]);
            try (NativeImage icon = read(ICON)) {
                NativeImage out = new NativeImage(icon.getWidth(), icon.getHeight(), false);
                int[] s = SHADES[coat];
                for (int y = 0; y < icon.getHeight(); y++) {
                    for (int x = 0; x < icon.getWidth(); x++) {
                        int p = icon.getPixelRGBA(x, y);
                        float l = norm(lum(p));
                        out.setPixelRGBA(x, y, (p & 0xFF000000) | abgr(shade(s[0], s[1], s[2], l)));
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

    private static void recolour(NativeImage tabby, NativeImage masks, NativeImage out, int coat) {
        int w = tabby.getWidth(), h = tabby.getHeight(), mw = masks.getWidth(), mh = masks.getHeight();
        int[] s = SHADES[coat];
        boolean patterned = s.length == 6;
        for (int y = 0; y < h; y++) {
            float my = (y + 0.5F) * mh / h - 0.5F;
            for (int x = 0; x < w; x++) {
                float mx = (x + 0.5F) * mw / w - 0.5F;
                int p = tabby.getPixelRGBA(x, y);
                float l = norm(lum(p));
                int c = shade(s[0], s[1], s[2], l);
                if (patterned) {
                    float k = sample(masks, mx, my, coat == 7 ? 0 : 8); // (a Siamese's points: red; a tuxedo's white: green)
                    c = mix(c, shade(s[3], s[4], s[5], l), k);
                }
                float keep = sample(masks, mx, my, 16); // (its eyes and nose: as they are)
                c = mix(c, (p & 0xFF) << 16 | (p >> 8 & 0xFF) << 8 | (p >> 16 & 0xFF), keep);
                // (as packed: ABGR - red lowest)
                out.setPixelRGBA(x, y, 0xFF000000 | abgr(c));
            }
        }
    }

    private static NativeImage read(ResourceLocation at) throws java.io.IOException {
        try (var in = Minecraft.getInstance().getResourceManager().open(at)) {
            return NativeImage.read(in);
        }
    }

    /** A mask's channel (shift: 0 red, 8 green, 16 blue) at (x, y), between its pixels: 0-1. */
    private static float sample(NativeImage m, float x, float y, int shift) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y);
        float fx = x - x0, fy = y - y0;
        float a = ch(m, x0, y0, shift), b = ch(m, x0 + 1, y0, shift), c = ch(m, x0, y0 + 1, shift), d = ch(m, x0 + 1, y0 + 1, shift);
        return ((a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy) / 255.0F;
    }

    private static float ch(NativeImage m, int x, int y, int shift) {
        x = Math.max(0, Math.min(m.getWidth() - 1, x));
        y = Math.max(0, Math.min(m.getHeight() - 1, y));
        return m.getPixelRGBA(x, y) >> shift & 0xFF;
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
