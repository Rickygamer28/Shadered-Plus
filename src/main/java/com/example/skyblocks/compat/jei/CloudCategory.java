package com.example.skyblocks.compat.jei;

import com.example.skyblocks.CloudBlock;
import com.example.skyblocks.ModItems;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** JEI: changing a cloud into another kind - what you use on it (a water bucket, a snowball, a copper ingot; shears back). */
public class CloudCategory implements IRecipeCategory<CloudCategory.Page> {
    public static final RecipeType<Page> TYPE = RecipeType.create("skyblocks", "cloud_changing", Page.class);
    private static final int WIDTH = 120, HEIGHT = 40;

    /** A change: any of these clouds, with this used on it, becomes that. */
    public record Page(List<ItemStack> from, ItemStack with, ItemStack to) {}

    private final IDrawable icon;

    public CloudCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(new ItemStack(ModItems.CLOUD.get()));
    }

    public static List<Page> pages() {
        List<Page> out = new ArrayList<>();
        for (CloudBlock.Kind to : CloudBlock.Kind.values()) {
            List<ItemStack> from = new ArrayList<>();
            for (CloudBlock.Kind k : CloudBlock.Kind.values()) {
                if (k != to) {
                    from.add(new ItemStack(CloudBlock.of(k)));
                }
            }
            if (to != CloudBlock.Kind.PLAIN) {
                // (shown from a plain cloud - though any other kind changes too)
                from.sort((a, b) -> a.is(ModItems.CLOUD.get()) ? -1 : b.is(ModItems.CLOUD.get()) ? 1 : 0);
            }
            out.add(new Page(from, new ItemStack(CloudBlock.changer(to)), new ItemStack(CloudBlock.of(to))));
        }
        return out;
    }

    @Override
    public RecipeType<Page> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.skyblocks.cloud_changing");
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    public int getWidth() {
        return WIDTH;
    }

    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, Page p, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 4, 4).addItemStacks(p.from());
        builder.addSlot(RecipeIngredientRole.CATALYST, 30, 4).addItemStack(p.with());
        builder.addSlot(RecipeIngredientRole.OUTPUT, 98, 4).addItemStack(p.to());
    }

    @Override
    public void draw(Page p, IRecipeSlotsView slots, GuiGraphics g, double mouseX, double mouseY) {
        g.drawString(Minecraft.getInstance().font, "+", 22, 8, 0xFF606060, false);
        g.fill(54, 11, 86, 13, 0xFF8A8A8A);
        for (int i = 0; i < 5; i++) {
            g.fill(82 + i, 7 + i, 84 + i, 17 - i, 0xFF8A8A8A);
        }
        g.drawString(Minecraft.getInstance().font, Component.translatable("jei.skyblocks.cloud_changing.use"), 0, HEIGHT - 10, 0xFF606060, false);
    }
}
