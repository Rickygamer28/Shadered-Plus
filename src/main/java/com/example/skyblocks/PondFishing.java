package com.example.skyblocks;

import com.example.skyblocks.mixin.FishingHookAccessor;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Fishing in a koi pond (either kind): a float cast onto one settles on its water and bobs there, and now and then
 * something bites - a splash, the float dipping - as in real water; reel in then for a small catch (the game's own
 * fish, a lily pad now and then). In a koi pond the koi come crowding round the float as it lands.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME)
public final class PondFishing {
    private PondFishing() {}

    private static final double SURFACE = 14.5 / 16.0;

    /** A float on a pond: settled, how long till the next bite (ticks; the server's), the dip of a bite (the client's). */
    private static final class Bobber {
        int wait;
        float dip;
        boolean wasBiting;
    }

    /** Each side its own (in one game both tick, on their own threads). */
    private static final Map<FishingHook, Bobber> SERVER = new WeakHashMap<>(), CLIENT = new WeakHashMap<>();

    @SubscribeEvent
    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof FishingHook hook) || hook.isRemoved()) {
            return;
        }
        Level level = hook.level();
        Map<FishingHook, Bobber> floats = level.isClientSide ? CLIENT : SERVER;
        Bobber f = floats.get(hook);
        BlockPos at = BlockPos.containing(hook.getX(), hook.getY() - 0.2, hook.getZ());
        BlockState state = level.getBlockState(at);
        if (hook.getHookedIn() != null || !(state.getBlock() instanceof KoiPondBlock)) {
            if (f != null) { // (pulled off it)
                floats.remove(hook);
                if (!level.isClientSide) {
                    ((FishingHookAccessor) hook).skyblocks$setNibble(0);
                    hook.getEntityData().set(FishingHookAccessor.skyblocks$biting(), false);
                }
            }
            return;
        }
        double surface = at.getY() + SURFACE;
        if (f == null) {
            if (hook.getY() > surface + 0.5 || hook.getDeltaMovement().y > 0.05) {
                return; // (still coming down)
            }
            f = new Bobber();
            floats.put(hook, f);
            if (level instanceof ServerLevel sl) {
                f.wait = wait(sl, hook);
                sl.playSound(null, hook.getX(), surface, hook.getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.15F, 1.4F);
                sl.sendParticles(ParticleTypes.SPLASH, hook.getX(), surface + 0.05, hook.getZ(), 6, 0.08, 0.0, 0.08, 0.0);
                if (state.getBlock() == ModBlocks.KOI_POND.get()) { // (the koi come crowding round it: as for food thrown in, where it landed)
                    AquariumEventPayload p = new AquariumEventPayload(at, 1, (int) Math.round((hook.getX() - at.getX()) * 100), (int) Math.round(SURFACE * 100),
                            (int) Math.round((hook.getZ() - at.getZ()) * 100), sl.random.nextInt(1 << 20));
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(sl, new net.minecraft.world.level.ChunkPos(at), p);
                }
            }
        }
        // floating on the water, bobbing; a bite pulls it under for a moment
        double y = surface - 0.06 + 0.012 * Math.sin(hook.tickCount * 0.2);
        if (level.isClientSide) {
            boolean biting = hook.getEntityData().get(FishingHookAccessor.skyblocks$biting());
            if (biting && !f.wasBiting) {
                f.dip = 0.22F;
            }
            f.wasBiting = biting;
            f.dip *= 0.82F;
            y -= f.dip;
        }
        hook.setPos(hook.getX(), y, hook.getZ());
        hook.setDeltaMovement(Vec3.ZERO);
        hook.setOnGround(false); // (not lying on the ground: it isn't thrown away after a minute)
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        FishingHookAccessor acc = (FishingHookAccessor) hook;
        int nibble = acc.skyblocks$nibble();
        if (nibble > 0) {
            acc.skyblocks$setNibble(--nibble);
            if (nibble == 0) { // (got away)
                hook.getEntityData().set(FishingHookAccessor.skyblocks$biting(), false);
                f.wait = wait(sl, hook);
            }
        } else if (--f.wait <= 0) { // a bite
            acc.skyblocks$setNibble(20 + sl.random.nextInt(21));
            hook.getEntityData().set(FishingHookAccessor.skyblocks$biting(), true);
            sl.playSound(null, hook.getX(), surface, hook.getZ(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.NEUTRAL, 0.25F,
                    1.0F + (sl.random.nextFloat() - sl.random.nextFloat()) * 0.4F);
            sl.sendParticles(ParticleTypes.SPLASH, hook.getX(), surface + 0.05, hook.getZ(), 10, 0.1, 0.0, 0.1, 0.0); // (not bubbles: they only last in real water)
            sl.sendParticles(ParticleTypes.FISHING, hook.getX(), surface + 0.02, hook.getZ(), 8, 0.1, 0.0, 0.1, 0.1);
        } else if (f.wait < 40 && sl.random.nextInt(6) == 0) { // (something coming up to it: a ripple or two)
            sl.sendParticles(ParticleTypes.FISHING, hook.getX() + (sl.random.nextDouble() - 0.5) * 0.5, surface + 0.02,
                    hook.getZ() + (sl.random.nextDouble() - 0.5) * 0.5, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    /** (the render test: every float on a pond bites next tick) */
    public static void testBite() {
        SERVER.values().forEach(b -> b.wait = Math.min(b.wait, 1));
    }

    /** (the render test: whether this hook is floating on a pond) */
    public static boolean onPond(FishingHook hook) {
        return SERVER.containsKey(hook);
    }

    /** How long till the next bite: 5 to 20 seconds, less with Lure. */
    private static int wait(ServerLevel sl, FishingHook hook) {
        int ticks = 100 + sl.random.nextInt(300);
        Player player = hook.getPlayerOwner();
        ItemStack rod = player == null ? ItemStack.EMPTY : rod(player);
        if (!rod.isEmpty()) {
            ticks -= (int) (EnchantmentHelper.getFishingTimeReduction(sl, rod, player) * 20.0F);
        }
        return Math.max(20, ticks);
    }

    private static ItemStack rod(Player player) {
        return player.getMainHandItem().getItem() instanceof FishingRodItem ? player.getMainHandItem()
                : player.getOffhandItem().getItem() instanceof FishingRodItem ? player.getOffhandItem() : ItemStack.EMPTY;
    }

    /** Reeled in during a bite on a pond: a pond's catch - the game's fish (no junk, no treasure), a lily pad now and then. */
    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        FishingHook hook = event.getHookEntity();
        if (!(hook.level() instanceof ServerLevel sl) || !SERVER.containsKey(hook) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        event.setCanceled(true); // (the hook's put away and the rod worn as ever: the catch is ours)
        SERVER.remove(hook);
        ItemStack rod = rod(player);
        LootParams params = new LootParams.Builder(sl).withParameter(LootContextParams.ORIGIN, hook.position())
                .withParameter(LootContextParams.TOOL, rod).withParameter(LootContextParams.THIS_ENTITY, hook)
                .withLuck(player.getLuck() + (rod.isEmpty() ? 0 : EnchantmentHelper.getFishingLuckBonus(sl, rod, player)))
                .create(LootContextParamSets.FISHING);
        List<ItemStack> catches = sl.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING_FISH).getRandomItems(params);
        if (sl.random.nextFloat() < 0.08F) {
            catches = List.of(new ItemStack(Items.LILY_PAD));
        }
        CriteriaTriggers.FISHING_ROD_HOOKED.trigger(player, rod, hook, catches);
        for (ItemStack stack : catches) {
            ItemEntity item = new ItemEntity(sl, hook.getX(), hook.getY(), hook.getZ(), stack);
            double dx = player.getX() - hook.getX(), dy = player.getY() - hook.getY(), dz = player.getZ() - hook.getZ();
            item.setDeltaMovement(dx * 0.1, dy * 0.1 + Math.sqrt(Math.sqrt(dx * dx + dy * dy + dz * dz)) * 0.08, dz * 0.1);
            sl.addFreshEntity(item);
            sl.addFreshEntity(new ExperienceOrb(sl, player.getX(), player.getY() + 0.5, player.getZ() + 0.5, sl.random.nextInt(6) + 1));
            if (stack.is(ItemTags.FISHES)) {
                player.awardStat(Stats.FISH_CAUGHT, 1);
            }
        }
    }
}
