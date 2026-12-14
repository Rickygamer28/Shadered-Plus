package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.HolderLookup;
import com.example.skyblocks.compat.ByteBufCodecs;
import com.example.skyblocks.compat.StreamCodec;
import com.example.skyblocks.compat.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import com.example.skyblocks.compat.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import com.example.skyblocks.compat.PacketDistributor;
import com.example.skyblocks.compat.IPayloadContext;
import org.jetbrains.annotations.Nullable;

/**
 * Sky glow (ModComponents.SKY_GLOW: a sky's name), given by crafting with a sky block or a sky liquid bucket:
 * arrows (up to 8 alike) and tridents leave a trail of the sky behind them in flight; elytra, behind you as you glide
 * (client/GlowTrails). An amethyst shard becomes a Sky Crystal, the sky armour trim's material - trimmed with it,
 * the armour's trim shows its sky (client/ArmorPaintRender, mixin/SmithingTrimSkyMixin).
 */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID)
public final class SkyGlow {
    private static final String TAG = "skyblocks_glow";
    public static final ResourceLocation TRIM_MATERIAL = new ResourceLocation(SkyBlocksMod.MOD_ID, "sky");

    private SkyGlow() {}

    @Nullable
    /** (1.20.1) An arrow shot as a sky-glowing stack: its sky noted on it (ArrowItemGlowMixin). */
    public static void mark(net.minecraft.world.entity.Entity arrow, String sky) {
        arrow.getPersistentData().putString(TAG, sky);
    }

    public static String of(ItemStack stack) {
        return stack.isEmpty() ? null : ModComponents.SKY_GLOW.get().get(stack);
    }

    @Nullable
    public static SkyblockType sky(@Nullable String name) {
        if (name == null) {
            return null;
        }
        try {
            return SkyblockType.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** The sky in a sky block or a sky liquid bucket, or null. */
    @Nullable
    public static SkyblockType skyIn(ItemStack stack) {
        if (stack.getItem() instanceof ModFluids.SkyLiquidBucketItem bucket) {
            return bucket.liquid.sky;
        }
        return SkyLiquidBucketRecipe.skyOf(stack);
    }

    /** What can take a sky's glow. */
    static boolean takes(ItemStack stack) {
        return stack.getItem() instanceof ArrowItem || stack.is(Items.TRIDENT) || stack.is(Items.ELYTRA) || stack.is(Items.AMETHYST_SHARD);
    }

    // ---- arrows and tridents in flight: their trail's sky, to the players who see them ----

    @SubscribeEvent
    public static void joined(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide && event.getEntity() instanceof AbstractArrow arrow) {
            String sky = of(((com.example.skyblocks.mixin.AbstractArrowInvoker) arrow).skyblocks$pickupItem());
            if (sky != null) {
                arrow.getPersistentData().putString(TAG, sky);
            }
        }
    }

    @SubscribeEvent
    public static void seen(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof AbstractArrow arrow && arrow.getPersistentData().contains(TAG) && event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, new Trail(arrow.getId(), arrow.getPersistentData().getString(TAG)));
        }
    }

    /** An arrow or trident (by its id) trailing a sky. */
    public record Trail(int id, String sky) implements CustomPacketPayload {
        public static final Type<Trail> TYPE = new Type<>(new ResourceLocation(SkyBlocksMod.MOD_ID, "glow_trail"));
        public static final StreamCodec<ByteBuf, Trail> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Trail::id, ByteBufCodecs.STRING_UTF8, Trail::sky, Trail::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(Trail p, IPayloadContext context) {
            context.enqueueWork(() -> com.example.skyblocks.client.GlowTrails.track(p.id, p.sky));
        }
    }

    // ---- the crafting: a sky block with what takes its glow ----

    public static final class InfuseRecipe extends CustomRecipe {
        public InfuseRecipe(net.minecraft.resources.ResourceLocation id121, CraftingBookCategory category) {
            super(id121, category);
        }

        @Override
        public boolean matches(net.minecraft.world.inventory.CraftingContainer container121, Level level) {
            CraftingInput input = CraftingInput.of(container121);
            return !assemble(container121, null).isEmpty();
        }

        @Override
        public ItemStack assemble(net.minecraft.world.inventory.CraftingContainer container121, net.minecraft.core.RegistryAccess registries) {
            CraftingInput input = CraftingInput.of(container121);
            ItemStack first = ItemStack.EMPTY;
            int count = 0;
            SkyblockType sky = null;
            for (int i = 0; i < input.size(); i++) {
                ItemStack stack = input.getItem(i);
                if (stack.isEmpty()) {
                    continue;
                }
                if (takes(stack) && (first.isEmpty() || ItemStack.isSameItemSameTags(first, stack))) {
                    first = stack;
                    count++;
                } else if (sky == null && (sky = skyIn(stack)) != null) {
                    // the sky block (or bucket)
                } else {
                    return ItemStack.EMPTY;
                }
            }
            if (first.isEmpty() || sky == null || count > 1 && !(first.getItem() instanceof ArrowItem)) {
                return ItemStack.EMPTY;
            }
            ItemStack out = first.is(Items.AMETHYST_SHARD) ? new ItemStack(ModItems.SKY_CRYSTAL.get()) : first.copyWithCount(count);
            ModComponents.SKY_GLOW.get().set(out, sky.name());
            return out;
        }

        /** (a sky liquid bucket gives its bucket back) */
        @Override
        public net.minecraft.core.NonNullList<ItemStack> getRemainingItems(net.minecraft.world.inventory.CraftingContainer container121) {
            CraftingInput input = CraftingInput.of(container121);
            net.minecraft.core.NonNullList<ItemStack> out = super.getRemainingItems(container121);
            for (int i = 0; i < input.size(); i++) {
                if (input.getItem(i).getItem() instanceof ModFluids.SkyLiquidBucketItem) {
                    out.set(i, new ItemStack(Items.BUCKET));
                }
            }
            return out;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ModSkyShapes.GLOW_RECIPE.get();
        }
    }
}
