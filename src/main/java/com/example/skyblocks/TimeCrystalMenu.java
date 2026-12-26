package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A time crystal's screen (client/TimeCrystalScreen): its speed, radius and switches (TimeCrystalPayload), its three
 * upgrade shard slots (TimeShardItem) and your inventory.
 */
public class TimeCrystalMenu extends AbstractContainerMenu {
    public static final DeferredHolder<MenuType<?>, MenuType<TimeCrystalMenu>> TYPE = SingularityMenu.MENUS.register("time_crystal",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create((id, inv, buf) -> new TimeCrystalMenu(id, inv, buf.readBlockPos())));
    /** Where things are in its screen (pixels): its shard slots' row (the first slot's left), its inventory. */
    public static final int SHARDS_X = 9, SHARDS_Y = 125, INVENTORY_X = 49, INVENTORY_Y = 148;

    public final BlockPos pos;
    private final Player player;

    public TimeCrystalMenu(int id, Inventory inventory, BlockPos pos) {
        super(TYPE.get(), id);
        this.pos = pos;
        this.player = inventory.player;
        IItemHandler handler = !player.level().isClientSide && player.level().getBlockEntity(pos) instanceof TimeCrystalBlockEntity be ? be.shards
                : new ItemStackHandler(3) {
                    @Override
                    public int getSlotLimit(int slot) {
                        return 1;
                    }

                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        return stack.getItem() instanceof TimeShardItem;
                    }
                };
        for (int i = 0; i < 3; i++) {
            addSlot(new SlotItemHandler(handler, i, SHARDS_X + i * 20, SHARDS_Y));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, INVENTORY_X + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, INVENTORY_X + col * 18, INVENTORY_Y + 58));
        }
    }

    public TimeCrystalBlockEntity crystal() {
        return player.level().getBlockEntity(pos) instanceof TimeCrystalBlockEntity t ? t : null;
    }

    @Override
    public boolean stillValid(Player player) {
        return crystal() != null && player.distanceToSqr(pos.getCenter()) <= 10.0 * 10.0;
    }

    /** Shift-click: a shard from your inventory into a free slot, or out of its slot into your inventory. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < 3) {
            if (!moveItemStackTo(stack, 3, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!(stack.getItem() instanceof TimeShardItem) || !moveItemStackTo(stack, 0, 3, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }
}
