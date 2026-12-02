package com.example.skyblocks.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * A picture drawn smoothly however the game asks for it: filtered, with its smaller copies (mipmaps) made after each
 * upload - a cover or a frame stays sharp up close and doesn't shimmer from afar. (The render types it's drawn with
 * ask for blocky sampling; that's ignored.)
 */
public class SmoothTexture extends DynamicTexture {
    public SmoothTexture(NativeImage image) {
        super(image);
    }

    @Override
    public void upload() {
        super.upload();
        mipmap(getId());
    }

    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, true);
    }

    /** Its smaller copies made, and it sampled through them. */
    public static void mipmap(int id) {
        GlStateManager._bindTexture(id);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 5);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
    }
}
