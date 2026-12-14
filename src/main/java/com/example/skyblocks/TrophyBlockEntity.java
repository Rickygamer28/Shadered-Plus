package com.example.skyblocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A trophy's engraving (kept on its item when broken: ModComponents.TROPHY). */
public class TrophyBlockEntity extends BlockEntity {
    private String name = "", game = "";
    private int score;

    public TrophyBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TROPHY.get(), pos, state);
    }

    public String name() {
        return name;
    }

    public String game() {
        return game;
    }

    public int score() {
        return score;
    }

    /** (1.20.1) Its engraving from the trophy item it was placed from (TrophyBlock.setPlacedBy). */
    public void fromItem(net.minecraft.world.item.ItemStack stack) {
        ModComponents.Trophy t = ModComponents.TROPHY.get().get(stack);
        if (t != null) {
            name = t.name();
            game = t.game();
            score = t.score();
            setChanged();
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.saveAdditional(tag);
        if (!name.isEmpty()) { // (1.20.1: copied onto its item when broken only if engraved)
            tag.putString("name", name);
            tag.putString("game", game);
            tag.putInt("score", score);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        super.load(tag);
        name = tag.getString("name");
        game = tag.getString("game");
        score = tag.getInt("score");
    }

    @Override
    public CompoundTag getUpdateTag() {
        net.minecraft.core.HolderLookup.Provider registries = com.example.skyblocks.compat.Compat.registries();
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
