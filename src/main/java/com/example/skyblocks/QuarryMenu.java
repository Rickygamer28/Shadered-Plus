package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * The quarry's screen (client/QuarryScreen): its upgrade slots, its fuel slot, what it's dug (its own 27 slots) and your
 * inventory; its settings come and go by QuarryPayload and its block entity.
 */
public class QuarryMenu extends AbstractContainerMenu {
    public static final DeferredHolder<MenuType<?>, MenuType<QuarryMenu>> TYPE = SingularityMenu.MENUS.register("quarry",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create((id, inv, buf) -> new QuarryMenu(id, inv, buf.readBlockPos())));
    /** (Laid out wide, not tall: what it's dug beside your inventory - the screen fits on a small window.) */
    public static final int W = 348, UPGRADES = 6, UPGRADES_X = 190, UPGRADES_Y = 30, FUEL_X = 264, FUEL_Y = 30, BUFFER_X = 8, BUFFER_Y = 124,
            INVENTORY_X = 178, INVENTORY_Y = 124, H = INVENTORY_Y + 80;
    /** Slots: 6 upgrades, fuel, 27 dug, then yours. */
    public static final int OWN = UPGRADES + 1 + 27;

    public final BlockPos pos;
    private final Player player;

    public QuarryMenu(int id, Inventory inventory, BlockPos pos) {
        super(TYPE.get(), id);
        this.pos = pos;
        this.player = inventory.player;
        QuarryBlockEntity q = player.level().getBlockEntity(pos) instanceof QuarryBlockEntity b ? b : null;
        IItemHandler up = q != null ? q.upgrades : new ItemStackHandler(UPGRADES) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getItem() instanceof QuarryUpgradeItem;
            }
        };
        IItemHandler fuel = q != null ? q.fuel : new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return stack.getBurnTime(RecipeType.SMELTING) > 0;
            }
        };
        IItemHandler buffer = q != null ? q.buffer : new ItemStackHandler(27);
        for (int i = 0; i < UPGRADES; i++) addSlot(new SlotItemHandler(up, i, UPGRADES_X + (i % 3) * 18, UPGRADES_Y + (i / 3) * 18));
        addSlot(new SlotItemHandler(fuel, 0, FUEL_X, FUEL_Y));
        for (int r = 0; r < 3; r++) {
            // (what it's dug: taken out, not put in)
            for (int c = 0; c < 9; c++) addSlot(new SlotItemHandler(buffer, c + r * 9, BUFFER_X + c * 18, BUFFER_Y + r * 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) addSlot(new Slot(inventory, c + r * 9 + 9, INVENTORY_X + c * 18, INVENTORY_Y + r * 18));
        }
        for (int c = 0; c < 9; c++) addSlot(new Slot(inventory, c, INVENTORY_X + c * 18, INVENTORY_Y + 58));
        // (its battery, to its screen: in two halves - what's sent is 16 bits a value)
        for (int half = 0; half < 2; half++) {
            final int shift = half * 16;
            addDataSlot(new net.minecraft.world.inventory.DataSlot() {
                @Override
                public int get() {
                    return q == null ? 0 : q.battery.getEnergyStored() >>> shift & 0xFFFF;
                }

                @Override
                public void set(int v) {
                    if (q != null) q.shownEnergy = q.shownEnergy & ~(0xFFFF << shift) | (v & 0xFFFF) << shift;
                }
            });
        }
    }

    public QuarryBlockEntity quarry() {
        return player.level().getBlockEntity(pos) instanceof QuarryBlockEntity q ? q : null;
    }

    /** Buttons: 0 start / stop, 1 the next look, 2 the area shown or not. */
    @Override
    public boolean clickMenuButton(Player player, int id) {
        QuarryBlockEntity q = quarry();
        if (q == null) return false;
        switch (id) {
            case 0 -> q.setRunning(!q.running());
            case 1 -> q.setSkin(q.skin() + 1);
            case 2 -> q.setShowArea(!q.showArea());
            case 3 -> q.cycleRedstone();
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean stillValid(Player player) {
        return quarry() != null && player.distanceToSqr(pos.getCenter()) <= 10 * 10;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < OWN) {
            if (!moveItemStackTo(stack, OWN, slots.size(), true)) return ItemStack.EMPTY;
        } else if (stack.getItem() instanceof QuarryUpgradeItem) {
            if (!moveItemStackTo(stack, 0, UPGRADES, false)) return ItemStack.EMPTY;
        } else if (stack.getBurnTime(RecipeType.SMELTING) > 0) {
            if (!moveItemStackTo(stack, UPGRADES, UPGRADES + 1, false)) return ItemStack.EMPTY;
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }
}
