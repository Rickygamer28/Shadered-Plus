package com.example.skyblocks;

import net.minecraft.world.level.block.Block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** A trophy's engraving (kept on its item when broken: ModComponents.TROPHY). */
public class TrophyBlockEntity extends BlockEntity {
    private String name = "", game = "";
    private int score, place = 1;
    /** The winner (their face on the plaque) - none on a trophy from before faces. */
    @Nullable
    private net.minecraft.world.item.component.ResolvableProfile profile;

    /** Client only: when it was seen to start spinning (seconds, LavaLampRenderer.seconds), and when it stopped. */
    public double spunAt = -100, stoppedAt = -100;
    public boolean spinSeen;

    /** (Server: when it was last cheered - right-clicked - so a burst isn't a blizzard.) */
    public long cheeredAt = -1000;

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

    public int place() {
        return place;
    }

    @Nullable
    public net.minecraft.world.item.component.ResolvableProfile profile() {
        return profile;
    }

    /** Engraved afresh (as a claimed trophy's item would be). */
    public void engrave(ModComponents.Trophy t) {
        name = t.name();
        game = t.game();
        score = t.score();
        place = t.place();
        profile = t.profile().orElse(null);
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        ModComponents.Trophy t = input.get(ModComponents.TROPHY.get());
        if (t != null) {
            name = t.name();
            game = t.game();
            score = t.score();
            place = t.place();
            profile = t.profile().orElse(null);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!name.isEmpty()) {
            components.set(ModComponents.TROPHY.get(), new ModComponents.Trophy(name, game, score, place, java.util.Optional.ofNullable(profile)));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("name", name);
        tag.putString("game", game);
        tag.putInt("score", score);
        tag.putInt("place", place);
        if (profile != null) {
            net.minecraft.world.item.component.ResolvableProfile.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, profile)
                    .ifSuccess(t -> tag.put("profile", t));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        name = tag.getString("name");
        game = tag.getString("game");
        score = tag.getInt("score");
        place = tag.contains("place") ? Math.max(1, Math.min(3, tag.getInt("place"))) : 1;
        profile = tag.contains("profile") ? net.minecraft.world.item.component.ResolvableProfile.CODEC
                .parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("profile")).result().orElse(null) : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Nullable
    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
