package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A cloud you can stand on: soft (you sink in a little; no fall damage) and springy (you jump higher off it), drawn as
 * drifting fluff (client/CloudRenderer) - a heap of them one soft cloud. Four kinds, each changed into the others by what
 * you use on it: a water bucket makes a rain cloud (rain under it: farmland watered, crops grow faster, cauldrons filled,
 * fires put out), a snowball a snow cloud (snow under it, building up in layers), a copper ingot a storm cloud (lightning
 * flickering in it, a rumble and a redstone pulse with each flash), shears a plain cloud again.
 */
public class CloudBlock extends BaseEntityBlock implements BlockSettings {
    public enum Kind {
        PLAIN("cloud"), RAIN("rain_cloud"), SNOW("snow_cloud"), STORM("storm_cloud");

        public final String id;

        Kind(String id) {
            this.id = id;
        }
    }

    /** A storm cloud's flash (a redstone pulse while it lasts). */
    public static final BooleanProperty FLASH = BooleanProperty.create("flash");
    /** A rain cloud's rain: a drizzle, rain (as it always was), a downpour. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty STRENGTH =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("strength", 0, 2);
    /** A plain cloud's dye (0 none, else a dye colour's id + 1): a soft pastel of it, still lit by the sky. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty COLOUR =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("colour", 0, 16);
    private static final VoxelShape STAND = box(0, 0, 0, 16, 13, 16);

    private final Kind kind;

    public CloudBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FLASH, false).setValue(STRENGTH, 1).setValue(COLOUR, 0));
    }

    public Kind kind() {
        return kind;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return simpleCodec(p -> new CloudBlock(p, kind));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FLASH, STRENGTH, COLOUR);
    }

    public static Block of(Kind kind) {
        return switch (kind) {
            case PLAIN -> ModBlocks.CLOUD.get();
            case RAIN -> ModBlocks.RAIN_CLOUD.get();
            case SNOW -> ModBlocks.SNOW_CLOUD.get();
            case STORM -> ModBlocks.STORM_CLOUD.get();
        };
    }

    /** What changes a cloud into this kind (shears: back to a plain cloud). */
    public static Item changer(Kind kind) {
        return switch (kind) {
            case PLAIN -> Items.SHEARS;
            case RAIN -> Items.WATER_BUCKET;
            case SNOW -> Items.SNOWBALL;
            case STORM -> Items.COPPER_INGOT;
        };
    }

    // ---- soft, springy ----

    /** You sink in a little (3 pixels). */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return STAND;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        entity.resetFallDistance(); // (soft: no fall damage)
        if (level.isClientSide && fallDistance > 1.5F) {
            for (int i = 0; i < 8; i++) {
                level.addParticle(ParticleTypes.CLOUD, entity.getX() + (level.random.nextDouble() - 0.5), pos.getY() + 0.85, entity.getZ() + (level.random.nextDouble() - 0.5),
                        (level.random.nextDouble() - 0.5) * 0.1, 0.02, (level.random.nextDouble() - 0.5) * 0.1);
            }
        }
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (level.isClientSide && level.random.nextInt(5) == 0 && entity.getDeltaMovement().horizontalDistanceSqr() > 1.0E-3) {
            level.addParticle(ParticleTypes.CLOUD, entity.getX() + (level.random.nextDouble() - 0.5) * 0.5, pos.getY() + 0.85,
                    entity.getZ() + (level.random.nextDouble() - 0.5) * 0.5, 0.0, 0.01, 0.0);
        }
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SimpleRenderedBlockEntity(ModBlockEntities.CLOUD.get(), pos, state);
    }

    // ---- changed by what's used on it ----

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // a plain cloud dyed (the whole cloud it's part of, a dye for it), or its colour sheared off
        if (kind == Kind.PLAIN && (stack.getItem() instanceof net.minecraft.world.item.DyeItem || stack.is(Items.SHEARS) && state.getValue(COLOUR) != 0)) {
            int colour = stack.getItem() instanceof net.minecraft.world.item.DyeItem dye ? dye.getDyeColor().getId() + 1 : 0;
            if (state.getValue(COLOUR) == colour) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide) {
                recolour(level, pos, colour);
                if (colour == 0) {
                    stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                    level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.2F);
                } else {
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        Kind to = null;
        for (Kind k : Kind.values()) {
            if (k != kind && stack.is(changer(k))) {
                to = k;
            }
        }
        if (to == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, of(to).defaultBlockState(), Block.UPDATE_ALL);
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos);
            switch (to) {
                case PLAIN -> {
                    stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
                    level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.2F);
                }
                case RAIN -> {
                    if (!player.getAbilities().instabuild) {
                        player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                    }
                    level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                case SNOW -> {
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.SNOW_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                case STORM -> {
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.5F, 1.6F);
                }
            }
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.4, 0.4, 0.4, 0.02);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    /** The plain cloud joined to pos (up to 512 blocks of it), all one colour. */
    private void recolour(Level level, BlockPos pos, int colour) {
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        todo.add(pos);
        seen.add(pos);
        while (!todo.isEmpty() && seen.size() <= 512) {
            BlockPos p = todo.poll();
            BlockState s = level.getBlockState(p);
            if (s.getValue(COLOUR) != colour) {
                level.setBlock(p, s.setValue(COLOUR, colour), Block.UPDATE_CLIENTS);
            }
            for (Direction d : Direction.values()) {
                BlockPos n = p.relative(d);
                if (!seen.contains(n) && level.getBlockState(n).is(this)) {
                    seen.add(n);
                    todo.add(n);
                }
            }
        }
    }

    // ---- a rain cloud's settings (sneak + right-click with an empty hand): how hard it rains ----

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return kind == Kind.RAIN ? List.of(STRENGTH) : List.of();
    }

    @Override
    public String settingsKey() {
        return "rain_cloud";
    }

    /** A setting changed: the whole cloud takes it (every rain cloud block joined to it, up to 64). */
    @Override
    public void applySetting(Level level, BlockPos pos, BlockState state, BlockState changed) {
        int to = changed.getValue(STRENGTH);
        java.util.ArrayDeque<BlockPos> open = new java.util.ArrayDeque<>(List.of(pos));
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(open);
        while (!open.isEmpty() && seen.size() <= 64) {
            BlockPos p = open.poll();
            BlockState s = level.getBlockState(p);
            if (!s.is(this)) continue;
            level.setBlock(p, s.setValue(STRENGTH, to), Block.UPDATE_ALL);
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (seen.add(q) && level.getBlockState(q).is(this)) open.add(q);
            }
        }
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (kind != Kind.RAIN || !player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---- rain, snow, lightning ----

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return kind == Kind.RAIN || kind == Kind.SNOW;
    }

    /** The first block under it that isn't air (within 16), or null - none, or another cloud right under it (only a cloud's underside rains). */
    @Nullable
    private static BlockPos under(Level level, BlockPos pos) {
        if (level.getBlockState(pos.below()).getBlock() instanceof CloudBlock) {
            return null;
        }
        BlockPos.MutableBlockPos p = pos.mutable();
        for (int i = 1; i <= 16; i++) {
            p.move(Direction.DOWN);
            if (level.isOutsideBuildHeight(p)) {
                return null;
            }
            if (!level.getBlockState(p).isAir()) {
                return p.immutable();
            }
        }
        return null;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // (a drizzle: half as often; a downpour: twice)
        int times = kind != Kind.RAIN ? 1 : switch (state.getValue(STRENGTH)) {
            case 0 -> random.nextBoolean() ? 1 : 0;
            case 2 -> 2;
            default -> 1;
        };
        for (int i = 0; i < times; i++) {
            fall(level, pos, random);
        }
    }

    /** Its rain or snow, once, on what's under it. */
    private void fall(ServerLevel level, BlockPos pos, RandomSource random) {
        BlockPos p = under(level, pos);
        if (p == null) {
            return;
        }
        BlockState s = level.getBlockState(p);
        if (kind == Kind.RAIN) {
            if (s.is(BlockTags.FIRE)) {
                level.removeBlock(p, false);
                level.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
                return;
            }
            if (s.is(Blocks.CAULDRON)) {
                level.setBlockAndUpdate(p, Blocks.WATER_CAULDRON.defaultBlockState());
                return;
            }
            if (s.is(Blocks.WATER_CAULDRON) && s.getValue(LayeredCauldronBlock.LEVEL) < 3) {
                level.setBlockAndUpdate(p, s.setValue(LayeredCauldronBlock.LEVEL, s.getValue(LayeredCauldronBlock.LEVEL) + 1));
                return;
            }
            if (s.getBlock() instanceof BonemealableBlock && s.isRandomlyTicking()) {
                // (a crop or sapling in its rain: grows as if it had more time - and its farmland's watered)
                s.randomTick(level, p, random);
                p = p.below();
                s = level.getBlockState(p);
            }
            if (s.getBlock() instanceof FarmBlock && s.getValue(FarmBlock.MOISTURE) < FarmBlock.MAX_MOISTURE) {
                level.setBlock(p, s.setValue(FarmBlock.MOISTURE, FarmBlock.MAX_MOISTURE), Block.UPDATE_CLIENTS);
            }
        } else if (kind == Kind.SNOW) {
            // a cauldron fills with powder snow; still water freezes over
            if (s.is(Blocks.CAULDRON)) {
                level.setBlockAndUpdate(p, Blocks.POWDER_SNOW_CAULDRON.defaultBlockState());
                return;
            }
            if (s.is(Blocks.POWDER_SNOW_CAULDRON) && s.getValue(LayeredCauldronBlock.LEVEL) < 3) {
                level.setBlockAndUpdate(p, s.setValue(LayeredCauldronBlock.LEVEL, s.getValue(LayeredCauldronBlock.LEVEL) + 1));
                return;
            }
            // lava cools under it: still lava into obsidian, flowing lava into cobblestone; fires go out
            if (s.is(BlockTags.FIRE)) {
                level.removeBlock(p, false);
                level.playSound(null, p, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
                return;
            }
            if (s.is(Blocks.LAVA)) {
                level.setBlockAndUpdate(p, (s.getFluidState().isSource() ? Blocks.OBSIDIAN : Blocks.COBBLESTONE).defaultBlockState());
                level.levelEvent(net.minecraft.world.level.block.LevelEvent.LAVA_FIZZ, p, 0);
                return;
            }
            if (s.is(Blocks.WATER) && s.getFluidState().isSource()) {
                level.setBlockAndUpdate(p, Blocks.ICE.defaultBlockState());
                level.playSound(null, p, SoundEvents.GLASS_PLACE, SoundSource.BLOCKS, 0.3F, 1.6F);
                return;
            }
            if (s.is(Blocks.SNOW)) {
                int layers = s.getValue(SnowLayerBlock.LAYERS);
                if (layers < 4) {
                    level.setBlockAndUpdate(p, s.setValue(SnowLayerBlock.LAYERS, layers + 1));
                }
                return;
            }
            BlockPos above = p.above();
            BlockState snow = Blocks.SNOW.defaultBlockState();
            if (level.getBlockState(above).isAir() && snow.canSurvive(level, above)) {
                level.setBlockAndUpdate(above, snow);
            }
        }
    }

    /** A storm cloud: a flash now and then (a redstone pulse while it lasts, and a rumble). */
    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (kind == Kind.STORM && !old.is(this)) {
            level.scheduleTick(pos, this, 40 + level.random.nextInt(160));
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (kind != Kind.STORM) {
            return;
        }
        if (!state.getValue(FLASH)) {
            level.setBlock(pos, state.setValue(FLASH, true), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 0.35F, 1.3F + random.nextFloat() * 0.5F);
            level.scheduleTick(pos, this, 4 + random.nextInt(4));
        } else {
            level.setBlock(pos, state.setValue(FLASH, false), Block.UPDATE_ALL);
            level.scheduleTick(pos, this, 60 + random.nextInt(240));
        }
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return kind == Kind.STORM;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return kind == Kind.STORM && state.getValue(FLASH) ? 15 : 0;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        boolean bottom = !(level.getBlockState(pos.below()).getBlock() instanceof CloudBlock);
        double x = pos.getX() + 0.1 + random.nextDouble() * 0.8, z = pos.getZ() + 0.1 + random.nextDouble() * 0.8;
        switch (kind) {
            case RAIN -> {
                if (bottom) {
                    // (a drizzle: a drop now and then; a downpour: streaming)
                    int strength = state.getValue(STRENGTH);
                    int drops = strength == 0 ? (random.nextBoolean() ? 1 : 0) : strength == 2 ? 6 : 2;
                    for (int i = 0; i < drops; i++) {
                        level.addParticle(ParticleTypes.FALLING_WATER, pos.getX() + random.nextDouble(), pos.getY() - 0.05, pos.getZ() + random.nextDouble(), 0.0, 0.0, 0.0);
                    }
                    com.example.skyblocks.client.Puddles.rain(level, pos, strength); // (client-only class: animateTick's only on a client)
                }
            }
            case SNOW -> {
                if (bottom && random.nextInt(2) == 0) {
                    level.addParticle(ParticleTypes.SNOWFLAKE, x, pos.getY() - 0.05, z, (random.nextDouble() - 0.5) * 0.02, -0.06, (random.nextDouble() - 0.5) * 0.02);
                }
            }
            case STORM -> {
                if (state.getValue(FLASH) || random.nextInt(12) == 0) {
                    level.addParticle(ParticleTypes.ELECTRIC_SPARK, x, pos.getY() + random.nextDouble(), z, 0.0, 0.0, 0.0);
                }
            }
            default -> {}
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks." + kind.id).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.cloud.soft").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.cloud.change").withStyle(ChatFormatting.DARK_AQUA));
        for (Kind k : Kind.values()) {
            if (k != kind) {
                tooltip.add(Component.translatable("tooltip.skyblocks.cloud.change_to", Component.translatable(changer(k).getDescriptionId()),
                        Component.translatable("block.skyblocks." + k.id)).withStyle(ChatFormatting.DARK_GRAY));
            }
        }
    }
}
