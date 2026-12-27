package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * A black hole: the world behind it seen bent round a black shadow (client/BlackHoleRenderer, shaders/core/black_hole).
 * The small one floats over a pedestal in a swirl of glowing dust (dyeable); the big one is three blocks across, with
 * a hot accretion disk. Purely decorative.
 */
public class BlackHoleBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<BlackHoleBlock> CODEC = simpleCodec(p -> new BlackHoleBlock(p, false));
    private static final VoxelShape PEDESTAL = Block.box(4.0, 0.0, 4.0, 12.0, 5.0, 12.0);
    private static final VoxelShape CORE = Block.box(5.0, 5.0, 5.0, 11.0, 11.0, 11.0);
    private final boolean big;

    /** Feeding: items dropped near it spiral in and are gone (it flares as it eats). Off at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty FEED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("feed");
    /** Gravity: players and mobs near it pulled gently in (sneaking, much less). Off at first. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty PULL =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("pull");

    public BlackHoleBlock(Properties properties, boolean big) {
        super(properties);
        this.big = big;
        registerDefaultState(stateDefinition.any().setValue(FEED, false).setValue(PULL, false));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FEED, PULL);
    }

    // ---- its settings (sneak + right-click with an empty hand) ----

    @Override
    public List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return List.of(FEED, PULL);
    }

    @Override
    public String settingsKey() {
        return "black_hole";
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) {
            return net.minecraft.world.InteractionResult.PASS;
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ---- feeding, gravity (on the server) ----

    /** Where its middle is, and how far it reaches (feeding / pulling). */
    private double centreY() {
        return big ? 0.5 : 0.62;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, GlowColourBlockEntity be) {
        if (!(state.getBlock() instanceof BlackHoleBlock hole) || (!state.getValue(FEED) && !state.getValue(PULL))
                || (level.getGameTime() + pos.hashCode()) % 2 != 0) {
            return;
        }
        boolean big = hole.big;
        net.minecraft.world.phys.Vec3 c = new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + hole.centreY(), pos.getZ() + 0.5);
        if (state.getValue(FEED)) {
            double reach = big ? 6.0 : 3.5, swallow = big ? 0.9 : 0.35;
            boolean ate = false;
            for (net.minecraft.world.entity.item.ItemEntity item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(c, c).inflate(reach), e -> e.isAlive() && !e.getItem().isEmpty())) {
                net.minecraft.world.phys.Vec3 to = c.subtract(item.position().add(0.0, item.getBbHeight() * 0.5, 0.0));
                double d = to.length();
                if (d > reach) continue;
                if (d < swallow) { // over the edge: gone
                    item.discard();
                    ate = true;
                    continue;
                }
                // spiralling in, faster the nearer (as the singularity's vacuum)
                net.minecraft.world.phys.Vec3 in = to.normalize();
                net.minecraft.world.phys.Vec3 round = new net.minecraft.world.phys.Vec3(-in.z, 0.0, in.x).normalize();
                double pull = 0.05 + 0.45 / Math.max(d * d, 0.5);
                net.minecraft.world.phys.Vec3 v = in.scale(Math.min(pull, 0.55)).add(round.scale(Math.min(0.25, 0.32 / Math.max(d, 0.7))));
                double lift = d < reach * 0.9 ? 0.08 + (item.onGround() ? 0.25 : 0.0) : 0.0;
                item.setDeltaMovement(item.getDeltaMovement().scale(0.5).add(v.scale(0.6)).add(0.0, lift, 0.0));
                item.hurtMarked = true;
            }
            if (ate) {
                level.blockEvent(pos, hole, 7, 0); // (the flare: every client near)
                level.playSound(null, pos, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.BLOCKS, big ? 0.6F : 0.35F, big ? 0.5F : 0.8F);
            }
        }
        if (state.getValue(PULL)) {
            double reach = big ? 7.0 : 4.0, rest = big ? 1.4 : 0.6;
            for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    new net.minecraft.world.phys.AABB(c, c).inflate(reach),
                    e -> e.isAlive() && !e.isSpectator() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand))) { // (armour stands stay put)
                if (e instanceof Player p && (p.getAbilities().flying || p.isCreative())) continue;
                net.minecraft.world.phys.Vec3 to = c.subtract(e.position().add(0.0, e.getBbHeight() * 0.5, 0.0));
                double d = to.length();
                if (d > reach) continue;
                boolean player = e instanceof Player;
                if (d < rest) { // right by it: held there, not flung on through and out the other side
                    if (!player) {
                        e.setDeltaMovement(e.getDeltaMovement().multiply(0.5, 0.7, 0.5));
                        e.hurtMarked = true;
                    }
                    continue;
                }
                double k = (big ? 0.06 : 0.04) * (1.0 - d / reach) * (e.isShiftKeyDown() ? 0.25 : 1.0);
                if (!player) { // (creatures: their speed eased off as they fall in, so they settle by it rather than swing past - players steer themselves)
                    e.setDeltaMovement(e.getDeltaMovement().multiply(0.85, 0.9, 0.85));
                }
                e.push(to.x / d * k, to.y / d * k * 0.5, to.z / d * k);
                e.hurtMarked = true;
            }
        }
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
                                                                                                        net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide || (!state.getValue(FEED) && !state.getValue(PULL)) ? null
                : createTickerHelper(type, ModBlockEntities.BLACK_HOLE.get(), BlackHoleBlock::serverTick);
    }

    /** A meal (7): a flare of light, sparks flung out (on each client). */
    @Override
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        if (id != 7) {
            return super.triggerEvent(state, level, pos, id, param);
        }
        if (level.isClientSide) {
            com.example.skyblocks.client.BlackHoleRenderer.fed(pos); // (client-only class, never loaded on a server)
            double cx = pos.getX() + 0.5, cy = pos.getY() + centreY(), cz = pos.getZ() + 0.5;
            for (int i = 0; i < (big ? 24 : 12); i++) {
                double a = level.random.nextDouble() * Math.PI * 2.0, s = (big ? 0.25 : 0.12) * (0.5 + level.random.nextDouble());
                level.addParticle(ParticleTypes.END_ROD, cx, cy, cz, Math.cos(a) * s, (level.random.nextDouble() - 0.5) * s * 0.5, Math.sin(a) * s);
            }
        }
        return true;
    }

    public boolean big() {
        return big;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return big ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return big ? CORE : PEDESTAL;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        double cx = pos.getX() + 0.5, cy = pos.getY() + (big ? 0.5 : 0.62), cz = pos.getZ() + 0.5;
        double reach = big ? 1.6 : 0.45;
        for (int i = 0; i < (big ? 3 : 1); i++) {
            if (random.nextInt(big ? 1 : 3) == 0) { // (dust falling in: portal particles drift from where they start to the middle)
                double a = random.nextDouble() * Math.PI * 2.0, r = reach * (0.7 + random.nextDouble() * 0.6);
                level.addParticle(ParticleTypes.PORTAL, cx, cy, cz, Math.cos(a) * r, (random.nextDouble() - 0.5) * r * 0.4, Math.sin(a) * r);
            }
        }
        if (random.nextInt(big ? 90 : 160) == 0) {
            level.playLocalSound(cx, cy, cz, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, big ? 0.6F : 0.3F, big ? 0.5F : 0.7F, false);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof DyeItem dye) || !(level.getBlockEntity(pos) instanceof GlowColourBlockEntity be)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            be.setColour(dye.getDyeColor().getTextureDiffuseColor());
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return GlowColourBlockEntity.blackHole(pos, state, big);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(big ? "tooltip.skyblocks.big_black_hole" : "tooltip.skyblocks.black_hole").withStyle(ChatFormatting.GRAY));
    }
}
