package com.example.skyblocks.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;

/** 1.21's CraftingInput, on 1.20.1's crafting container (the whole grid, as 1.21 hands recipes). */
public final class CraftingInput {
    private final CraftingContainer container;

    private CraftingInput(CraftingContainer container) {
        this.container = container;
    }

    public static CraftingInput of(CraftingContainer container) {
        return new CraftingInput(container);
    }

    public int width() {
        return container.getWidth();
    }

    public int height() {
        return container.getHeight();
    }

    public int size() {
        return container.getContainerSize();
    }

    public ItemStack getItem(int i) {
        return container.getItem(i);
    }

    public ItemStack getItem(int x, int y) {
        return container.getItem(x + y * container.getWidth());
    }

    public boolean isEmpty() {
        return container.isEmpty();
    }

    public int ingredientCount() {
        int n = 0;
        for (int i = 0; i < size(); i++) {
            if (!getItem(i).isEmpty()) n++;
        }
        return n;
    }

    public List<ItemStack> items() {
        List<ItemStack> out = new ArrayList<>(size());
        for (int i = 0; i < size(); i++) out.add(getItem(i));
        return out;
    }

    public CraftingContainer container() {
        return container;
    }
}
