package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** Holds the client-side renderable model (like Shadered's MaxwellEntity); nothing is saved. */
public class OiiaCatBlockEntity extends BlockEntity {
    /** Client only: Shadered RenderableModels (walking cat / loaf pose), kept as Object so the server never loads client classes. */
    public Object clientModel;
    public Object clientSpinModel;

    /** Client only: game time when the current redstone signal started (-1 = not powered), to start the animation from frame 0. */
    public long animationStart = -1;

    /** How fast it spins (0 slow, 1 as ever, 2 fast: a clock) and whether it dances to music near (glowstone dust). */
    private int speed = 1;
    private boolean dance;
    /** Client only: how far into its spin it's got dancing (seconds of its animation), and when last moved (ns). */
    public float danceSeconds;
    public long danceAt;

    public int speed() {
        return speed;
    }

    public boolean dance() {
        return dance;
    }

    /** Its spin's pace, times as ever. */
    public float pace() {
        return speed == 0 ? 0.55F : speed == 2 ? 1.8F : 1.0F;
    }

    public void setSpin(int speed, boolean dance) {
        this.speed = Math.floorMod(speed, 3);
        this.dance = dance;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** Its coat (OiiaCatCoat). */
    private int coat;

    public int coat() {
        return coat;
    }

    public void setCoat(int coat) {
        this.coat = OiiaCatCoat.clamp(coat);
        clientModel = clientSpinModel = null; // (drawn again, in its new coat)
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void applyImplicitComponents(net.minecraft.world.level.block.entity.BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        coat = OiiaCatCoat.clamp(input.getOrDefault(ModComponents.COAT.get(), 0));
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (coat != 0) builder.set(ModComponents.COAT.get(), coat);
    }

    @Override
    public void removeComponentsFromTag(net.minecraft.nbt.CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("coat");
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int was = coat;
        coat = OiiaCatCoat.clamp(tag.getInt("coat"));
        if (coat != was) clientModel = clientSpinModel = null;
        speed = tag.contains("speed") ? Math.floorMod(tag.getInt("speed"), 3) : 1;
        dance = tag.getBoolean("dance");
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (speed != 1) tag.putInt("speed", speed);
        if (dance) tag.putBoolean("dance", true);
        if (coat != 0) tag.putInt("coat", coat);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    /** A clock (its pace) or glowstone dust (dancing to music on / off) on a cat block: its own, or a big cat's (at its master). */
    public static net.minecraft.world.ItemInteractionResult spinItem(net.minecraft.world.item.ItemStack stack, net.minecraft.world.level.Level level, BlockPos at,
                                                                     net.minecraft.world.entity.player.Player player) {
        boolean clock = stack.is(net.minecraft.world.item.Items.CLOCK), glow = stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST);
        if (!(clock || glow) || at == null || !(level.getBlockEntity(at) instanceof OiiaCatBlockEntity cat)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (clock) cat.setSpin(cat.speed() + 1, cat.dance());
            else cat.setSpin(cat.speed(), !cat.dance());
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(clock ? "message.skyblocks.oiia_cat.speed." + cat.speed()
                    : cat.dance() ? "message.skyblocks.oiia_cat.dance_on" : "message.skyblocks.oiia_cat.dance_off"), true);
            level.playSound(null, at, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.5F);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    public OiiaCatBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.OIIA_CAT.get(), pos, state);
    }

    protected OiiaCatBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** How many times the small cat's size to draw it (0 = not set up yet: don't draw). */
    public int size() {
        return 1;
    }

    public Direction facing() {
        return getBlockState().getValue(OiiaCatBlock.FACING);
    }

    public boolean powered() {
        return getBlockState().getValue(OiiaCatBlock.POWERED);
    }

    /** Where the cat's centre is inside this block, on x and z (the small cat stands in the middle). */
    public double centerOffset() {
        return 0.5;
    }
}
