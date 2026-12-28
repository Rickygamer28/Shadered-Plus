package com.example.skyblocks.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The particle accelerator's two beam colours for what it's smashing: the two strongest colours in the item's picture
 * (by hue, the most and most vivid pixels), made bright - or, for nothing or a grey item, cyan and pink as always.
 * Worked out once for each item.
 */
final class BeamColours {
    static final float[] PLAIN = {0.35F, 0.95F, 1.0F, 1.0F, 0.4F, 0.9F};
    private static final Map<Item, float[]> KNOWN = new HashMap<>();
    private static final int BINS = 12;

    private BeamColours() {}

    static float[] of(ItemStack stack) {
        if (stack.isEmpty()) {
            return PLAIN;
        }
        return KNOWN.computeIfAbsent(stack.getItem(), k -> work(stack));
    }

    private static float[] work(ItemStack stack) {
        try {
            Minecraft mc = Minecraft.getInstance();
            TextureAtlasSprite sprite = mc.getItemRenderer().getModel(stack, mc.level, null, 0).getParticleIcon();
            NativeImage image = sprite.contents().byMipLevel[0];
            int w = sprite.contents().width(), h = sprite.contents().height();
            float[] weight = new float[BINS], sr = new float[BINS], sg = new float[BINS], sb = new float[BINS];
            float total = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    if ((abgr >>> 24) < 128) {
                        continue;
                    }
                    float r = (abgr & 255) / 255.0F, g = (abgr >> 8 & 255) / 255.0F, b = (abgr >> 16 & 255) / 255.0F;
                    float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
                    float sat = max <= 0 ? 0 : (max - min) / max;
                    total++;
                    if (sat < 0.25F || max < 0.2F) {
                        continue;
                    }
                    int bin = Math.floorMod(Math.round(hue(r, g, b, max, min) * BINS), BINS);
                    float wgt = sat * max;
                    weight[bin] += wgt;
                    sr[bin] += r * wgt;
                    sg[bin] += g * wgt;
                    sb[bin] += b * wgt;
                }
            }
            int first = -1, second = -1;
            for (int i = 0; i < BINS; i++) {
                if (first < 0 || weight[i] > weight[first]) {
                    first = i;
                }
            }
            if (first < 0 || total == 0 || weight[first] < total * 0.04F) {
                return PLAIN; // (nothing colourful in it)
            }
            for (int i = 0; i < BINS; i++) {
                int apart = Math.min(Math.floorMod(i - first, BINS), Math.floorMod(first - i, BINS));
                if (apart >= 2 && weight[i] > weight[first] * 0.15F && (second < 0 || weight[i] > weight[second])) {
                    second = i;
                }
            }
            float[] a = vivid(sr[first] / weight[first], sg[first] / weight[first], sb[first] / weight[first], 0.0F);
            float[] b = second >= 0 ? vivid(sr[second] / weight[second], sg[second] / weight[second], sb[second] / weight[second], 0.0F)
                    : vivid(sr[first] / weight[first], sg[first] / weight[first], sb[first] / weight[first], 0.08F); // (one colour: a neighbour of it)
            return new float[] {a[0], a[1], a[2], b[0], b[1], b[2]};
        } catch (RuntimeException e) {
            return PLAIN;
        }
    }

    private static float hue(float r, float g, float b, float max, float min) {
        float d = max - min;
        if (d <= 0) {
            return 0;
        }
        float h = max == r ? (g - b) / d : max == g ? 2 + (b - r) / d : 4 + (r - g) / d;
        return Mth.positiveModulo(h / 6.0F, 1.0F);
    }

    /** As bright as it goes, at least fairly vivid (turned round the colour wheel a little: {@code shift}). */
    private static float[] vivid(float r, float g, float b, float shift) {
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float sat = max <= 0 ? 0 : (max - min) / max;
        int rgb = Mth.hsvToRgb(Mth.positiveModulo(hue(r, g, b, max, min) + shift, 1.0F), Mth.clamp(Math.max(sat, 0.55F), 0.0F, 0.9F), 1.0F);
        return new float[] {(rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F};
    }
}
