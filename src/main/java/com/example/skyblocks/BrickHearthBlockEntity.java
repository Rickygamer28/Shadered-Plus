package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Every part of a brick hearth: the stone and the wood it is made of (set by right-clicking it with a block; shown by
 * client/HearthModel). The main part also keeps the flame's colour.
 */
public class BrickHearthBlockEntity extends GlowColourBlockEntity {
    public static final ModelProperty<BlockState> STONE = new ModelProperty<>();
    public static final ModelProperty<BlockState> WOOD = new ModelProperty<>();
    @Nullable private BlockState stone, wood;

    public BrickHearthBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BRICK_HEARTH.get(), pos, state, 0xFF8A1E);
    }

    // ---- cooking (the main part): up to four things roasting over its fire, done in a campfire's time ----

    public static final int SLOTS = 4;
    private final net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> roasting =
            net.minecraft.core.NonNullList.withSize(SLOTS, net.minecraft.world.item.ItemStack.EMPTY);
    private final int[] cooked = new int[SLOTS], cookTime = new int[SLOTS];
    /** Burning fuel (BrickHearthBlock.FUEL): ticks of burning left - a full load and the most it holds. */
    public static final int FUEL_MAX = 9600;
    private int fuel;
    /** When it last roared up (blaze powder): the game time, or long ago. */
    public long flareAt = -1000;

    public int fuel() { return fuel; }

    public void setFuel(int fuel) {
        this.fuel = Math.max(0, Math.min(FUEL_MAX, fuel));
        setChanged();
    }

    /** Fed: as long as the thing burns in a furnace, up to the most it holds; false if it's full. */
    public boolean feed(int ticks) {
        if (fuel >= FUEL_MAX - 200) return false;
        setFuel(fuel + ticks);
        return true;
    }

    /** What's left of its logs, 0 .. 3, for its model. */
    public int logs() {
        return fuel <= 0 ? 0 : Math.min(3, 1 + fuel * 3 / FUEL_MAX);
    }

    /** (Client: where its smoke comes out - the top of its chimney, or nowhere under a roof - looked for now and then.) */
    @Nullable public BlockPos smokeAt;
    public long smokeLooked = -1000;

    public net.minecraft.world.item.ItemStack roasting(int i) {
        return roasting.get(i);
    }

    public net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> roastingAll() {
        return roasting;
    }

    /** Hung over the fire, if there's room and it can be cooked on a campfire (one of it). */
    public boolean roast(net.minecraft.world.item.ItemStack food) {
        if (level == null) return false;
        var recipe = level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING,
                new net.minecraft.world.item.crafting.SingleRecipeInput(food), level);
        if (recipe.isEmpty()) return false;
        for (int i = 0; i < SLOTS; i++) {
            if (roasting.get(i).isEmpty()) {
                roasting.set(i, food.copyWithCount(1));
                cooked[i] = 0;
                cookTime[i] = recipe.get().value().getCookingTime();
                changed();
                return true;
            }
        }
        return false;
    }

    /** (The render test: this one nearly done.) */
    public void cookAlmost(int i) {
        cooked[i] = Math.max(0, cookTime[i] - 40);
    }

    /** (Server, the main part, every tick: lit, its food cooking - done, it pops out in front; and its warmth for those near.) */
    public static void serverTick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, BrickHearthBlockEntity be) {
        if (!state.getValue(BrickHearthBlock.LIT)) return;
        if (state.getValue(BrickHearthBlock.FUEL)) { // (burning fuel: down a tick; its logs drawn smaller as it goes; out when spent)
            be.fuel = Math.max(0, be.fuel - 1);
            if (be.fuel % 20 == 0) be.setChanged();
            int logs = be.logs();
            if (logs != state.getValue(BrickHearthBlock.LOGS) || be.fuel == 0) {
                boolean out = be.fuel == 0;
                BrickHearthBlock.setAll(level, state.getValue(BrickHearthBlock.FACING), pos,
                        o -> out ? o.setValue(BrickHearthBlock.LOGS, 0).setValue(BrickHearthBlock.LIT, false) : o.setValue(BrickHearthBlock.LOGS, logs));
                if (out) {
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, 0.4F, 0.9F);
                    return;
                }
            }
        }
        net.minecraft.core.Direction f = state.getValue(BrickHearthBlock.FACING), across = f.getClockWise();
        double cx = pos.getX() + 0.5 + across.getStepX() * 0.5, cz = pos.getZ() + 0.5 + across.getStepZ() * 0.5;
        for (int i = 0; i < SLOTS; i++) {
            net.minecraft.world.item.ItemStack food = be.roasting.get(i);
            if (food.isEmpty() || ++be.cooked[i] < be.cookTime[i]) continue;
            var input = new net.minecraft.world.item.crafting.SingleRecipeInput(food);
            net.minecraft.world.item.ItemStack done = level.getRecipeManager()
                    .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CAMPFIRE_COOKING, input, level)
                    .map(r -> r.value().assemble(input, level.registryAccess())).orElse(food);
            be.roasting.set(i, net.minecraft.world.item.ItemStack.EMPTY);
            be.cooked[i] = 0;
            double along = (i - 1.5) * 0.28;
            net.minecraft.world.entity.item.ItemEntity out = new net.minecraft.world.entity.item.ItemEntity(level,
                    cx + across.getStepX() * along + f.getStepX() * 0.75, pos.getY() + 0.45, cz + across.getStepZ() * along + f.getStepZ() * 0.75, done);
            out.setDeltaMovement(f.getStepX() * 0.12, 0.18, f.getStepZ() * 0.12);
            level.addFreshEntity(out);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.LAVA_POP, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.6F);
            be.changed();
        }
        // its warmth: those near it (in the room, by the fire) slowly healed, and thawed if they're freezing
        if ((level.getGameTime() + pos.hashCode()) % 40 == 0) {
            net.minecraft.world.phys.Vec3 fire = new net.minecraft.world.phys.Vec3(cx + f.getStepX() * 0.5, pos.getY() + 0.5, cz + f.getStepZ() * 0.5);
            for (net.minecraft.world.entity.player.Player p : level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,
                    new net.minecraft.world.phys.AABB(fire, fire).inflate(4.5), p -> p.isAlive() && !p.isSpectator())) {
                if (p.position().distanceTo(fire) > 4.5) continue;
                if (p.getHealth() < p.getMaxHealth()) p.heal(1.0F);
                if (p.getTicksFrozen() > 0) p.setTicksFrozen(0);
            }
        }
    }

    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Nullable public BlockState stone() { return stone; }
    @Nullable public BlockState wood() { return wood; }

    public void setMaterials(@Nullable BlockState stone, @Nullable BlockState wood) {
        this.stone = stone;
        this.wood = wood;
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (stone != null) tag.put("stone", NbtUtils.writeBlockState(stone));
        if (wood != null) tag.put("wood", NbtUtils.writeBlockState(wood));
        if (fuel > 0) tag.putInt("fuel", fuel);
        boolean any = false;
        for (net.minecraft.world.item.ItemStack s : roasting) any |= !s.isEmpty();
        if (any) {
            net.minecraft.world.ContainerHelper.saveAllItems(tag, roasting, registries);
            tag.putIntArray("cooked", cooked);
            tag.putIntArray("cook_time", cookTime);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        BlockState s0 = stone, w0 = wood;
        var blocks = registries.lookupOrThrow(Registries.BLOCK);
        stone = tag.contains("stone") ? NbtUtils.readBlockState(blocks, tag.getCompound("stone")) : null;
        wood = tag.contains("wood") ? NbtUtils.readBlockState(blocks, tag.getCompound("wood")) : null;
        fuel = tag.getInt("fuel");
        for (int i = 0; i < SLOTS; i++) roasting.set(i, net.minecraft.world.item.ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(tag, roasting, registries);
        int[] c = tag.getIntArray("cooked"), t = tag.getIntArray("cook_time");
        for (int i = 0; i < SLOTS; i++) {
            cooked[i] = i < c.length ? c[i] : 0;
            cookTime[i] = i < t.length ? t[i] : 600;
        }
        if (level != null && level.isClientSide && (s0 != stone || w0 != wood)) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE); // (redraw the chunk)
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        requestModelDataUpdate();
    }

    @Override
    public ModelData getModelData() {
        ModelData.Builder b = ModelData.builder();
        if (stone != null) b.with(STONE, stone);
        if (wood != null) b.with(WOOD, wood);
        return b.build();
    }
}
