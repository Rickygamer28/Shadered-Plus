package com.example.skyblocks.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 1.21's vanilla data components Shadered+ uses, on 1.20.1's stack NBT. */
public final class DataComponents {
    private DataComponents() {}

    /** A stack's own custom data: its whole tag (1.20.1 keeps everything there). */
    public static final DataComponentType<CustomData> CUSTOM_DATA = new DataComponentType<>(null) {
        @Override
        public CustomData get(ItemStack stack) {
            return stack.getTag() == null ? null : CustomData.of(stack.getTag());
        }

        @Override
        public CustomData set(ItemStack stack, @Nullable CustomData value) {
            stack.setTag(value == null || value.isEmpty() ? null : value.copyTag());
            return null;
        }

        @Override
        public boolean has(ItemStack stack) {
            return stack.getTag() != null;
        }
    };

    /** A block item's block entity data (BlockEntityTag). */
    public static final DataComponentType<CustomData> BLOCK_ENTITY_DATA = new DataComponentType<>(null) {
        @Override
        public CustomData get(ItemStack stack) {
            CompoundTag t = stack.getTagElement("BlockEntityTag");
            return t == null ? null : CustomData.of(t);
        }

        @Override
        public CustomData set(ItemStack stack, @Nullable CustomData value) {
            if (value == null) {
                stack.removeTagKey("BlockEntityTag");
            } else {
                stack.getOrCreateTag().put("BlockEntityTag", value.copyTag());
            }
            return null;
        }

        @Override
        public boolean has(ItemStack stack) {
            return stack.getTagElement("BlockEntityTag") != null;
        }
    };

    /** A block item's block state properties (BlockStateTag). */
    public static final DataComponentType<BlockItemStateProperties> BLOCK_STATE = new DataComponentType<>(null) {
        @Override
        public BlockItemStateProperties get(ItemStack stack) {
            CompoundTag t = stack.getTagElement("BlockStateTag");
            return t == null ? null : new BlockItemStateProperties(t.copy());
        }

        @Override
        public BlockItemStateProperties set(ItemStack stack, @Nullable BlockItemStateProperties value) {
            if (value == null || value.tag().isEmpty()) {
                stack.removeTagKey("BlockStateTag");
            } else {
                stack.getOrCreateTag().put("BlockStateTag", value.tag().copy());
            }
            return null;
        }

        @Override
        public boolean has(ItemStack stack) {
            return stack.getTagElement("BlockStateTag") != null;
        }
    };

    /** A stack's anvil name. */
    public static final DataComponentType<Component> CUSTOM_NAME = new DataComponentType<>(null) {
        @Override
        public Component get(ItemStack stack) {
            return stack.hasCustomHoverName() ? stack.getHoverName() : null;
        }

        @Override
        public Component set(ItemStack stack, @Nullable Component value) {
            if (value == null) {
                stack.resetHoverName();
            } else {
                stack.setHoverName(value);
            }
            return null;
        }

        @Override
        public boolean has(ItemStack stack) {
            return stack.hasCustomHoverName();
        }
    };

    /** A dyed item's colour (display.color). */
    public static final DataComponentType<DyedItemColor> DYED_COLOR = new DataComponentType<>(null) {
        @Override
        public DyedItemColor get(ItemStack stack) {
            CompoundTag d = stack.getTagElement("display");
            return d != null && d.contains("color", 99) ? new DyedItemColor(d.getInt("color"), true) : null;
        }

        @Override
        public DyedItemColor set(ItemStack stack, @Nullable DyedItemColor value) {
            if (value == null) {
                CompoundTag d = stack.getTagElement("display");
                if (d != null) d.remove("color");
            } else {
                stack.getOrCreateTagElement("display").putInt("color", value.rgb());
            }
            return null;
        }

        @Override
        public boolean has(ItemStack stack) {
            CompoundTag d = stack.getTagElement("display");
            return d != null && d.contains("color", 99);
        }
    };

    public record DyedItemColor(int rgb, boolean showInTooltip) {
        /** (1.21: a stack's dyed colour, or the default) */
        public static int getOrDefault(ItemStack stack, int fallback) {
            DyedItemColor d = DYED_COLOR.get(stack);
            return d != null ? d.rgb() : fallback;
        }
    }
}
