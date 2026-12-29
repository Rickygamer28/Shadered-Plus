package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.BaseEntityBlock;

/**
 * Rain glass: rain running down a window. Works like the water caustics block: right-click it with a full block or a
 * Shadered sky block to see it behind the wet glass; sneak + right-click with an empty hand to take it out. Drawn by
 * client/WaterCausticsModel with the rain textures (tools/make_rain_glass.py).
 */
public class RainGlassBlock extends WaterCausticsBlock {
    public static final MapCodec<RainGlassBlock> CODEC = simpleCodec(RainGlassBlock::new);

    /** How wet: a few drops, rain (as it always was), streaming. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty DROPS =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("drops", 0, 2);
    /** Following the weather outside: a few drops when it's clear, rain when it rains, streaming in a storm. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty WEATHER =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("weather");

    /** A soft patter of rain on the glass when you're near (client/RainGlassPatter): louder the wetter it is. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty PATTER =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("patter");

    public RainGlassBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(DROPS, 1).setValue(WEATHER, false).setValue(PATTER, true));
    }

    /** (On the client, now and then while you're near: its patter started, if none nearer's playing.) */
    @Override
    public void animateTick(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                            net.minecraft.util.RandomSource random) {
        super.animateTick(state, level, pos, random);
        if (state.getValue(PATTER)) {
            com.example.skyblocks.client.ClientAccess.rainGlassPatter(pos);
        }
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState> builder) {
        builder.add(DROPS, WEATHER, PATTER);
    }

    // ---- its settings (right-click with an empty hand) ----

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return java.util.List.of(DROPS, WEATHER, PATTER);
    }

    @Override
    public String settingsKey() {
        return "rain_glass";
    }

    @Override
    public void applySetting(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state,
                             net.minecraft.world.level.block.state.BlockState changed) {
        if (changed.getValue(WEATHER)) {
            changed = changed.setValue(DROPS, weatherDrops(level, pos));
            level.scheduleTick(pos, this, 100);
        }
        level.setBlock(pos, changed, net.minecraft.world.level.block.Block.UPDATE_ALL);
    }

    /** How wet the weather makes it: a few drops when clear (or where it never rains), rain, streaming in a storm. */
    private static int weatherDrops(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (!level.isRaining() || level.getBiome(pos).value().getPrecipitationAt(pos) == net.minecraft.world.level.biome.Biome.Precipitation.NONE) {
            return 0;
        }
        return level.isThundering() ? 2 : 1;
    }

    @Override
    protected void onPlace(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                           net.minecraft.world.level.block.state.BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (state.getValue(WEATHER) && !old.is(this)) {
            level.scheduleTick(pos, this, 100);
        }
    }

    /** (Following the weather: looked at every 5 seconds.) */
    @Override
    protected void tick(net.minecraft.world.level.block.state.BlockState state, net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos,
                        net.minecraft.util.RandomSource random) {
        if (!state.getValue(WEATHER)) {
            return;
        }
        int drops = weatherDrops(level, pos);
        if (drops != state.getValue(DROPS)) {
            level.setBlock(pos, state.setValue(DROPS, drops), net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
        level.scheduleTick(pos, this, 100);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean holds(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return !(state.getBlock() instanceof WaterCausticsBlock) && !state.hasBlockEntity()
                && state.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL
                && net.minecraft.world.level.block.Block.isShapeFullBlock(state.getShape(level, pos));
    }

    /**
     * See-through like glass: it doesn't hide the faces next to it (a glass behind it showed a hole down to the sky), and
     * the faces between two rain glass blocks are left out, like glass.
     */
    @Override
    protected boolean skipRendering(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.state.BlockState next, net.minecraft.core.Direction dir) {
        return next.is(this) || super.skipRendering(state, next, dir);
    }

    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.rain_glass").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.water_caustics_clear").withStyle(ChatFormatting.GRAY));
    }
}
