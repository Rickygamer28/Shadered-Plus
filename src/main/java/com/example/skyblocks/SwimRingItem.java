package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * A swim ring, worn round the waist (the legs slot): in water it keeps you floating high at the surface - riding up
 * and down a wave machine's waves, which carry you along. Sneak to sink under.
 */
@EventBusSubscriber(modid = SkyBlocksMod.MOD_ID)
public class SwimRingItem extends Item implements Equipable {
    /** How far below the water's top your feet float (the ring at the surface, round your waist). */
    private static final double SINK = 0.76;

    public SwimRingItem(Properties properties) {
        super(properties);
    }

    @Override
    public EquipmentSlot getEquipmentSlot() {
        return EquipmentSlot.LEGS;
    }

    @Override
    public Holder<SoundEvent> getEquipSound() {
        return SoundEvents.ARMOR_EQUIP_LEATHER;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return swapWithEquipmentSlot(this, level, player, hand);
    }

    public static boolean wearing(Player p) {
        return p.getItemBySlot(EquipmentSlot.LEGS).is(ModItems.SWIM_RING.get());
    }

    /** Its up-and-down speed next, drawn to float at the water's top (y) - riding it, not bobbing far off it. */
    public static double floatSpeed(Player p, double vy, double top) {
        double want = top - SINK;
        return Mth.clamp(vy * 0.5 + (want - p.getY()) * 0.3, -0.12, 0.14);
    }

    /** The top of still water over where the player is, or NaN. */
    private static double stillTop(Player p) {
        BlockPos at = p.blockPosition();
        for (int dy = 2; dy >= -1; dy--) {
            BlockPos q = at.above(dy);
            FluidState f = p.level().getFluidState(q);
            if (f.is(FluidTags.WATER) && !p.level().getFluidState(q.above()).is(FluidTags.WATER)) {
                return q.getY() + f.getHeight(p.level(), q);
            }
        }
        return Double.NaN;
    }

    /** (Its own player's client: their movement is theirs.) Floating at the top, on any water. */
    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (!p.level().isClientSide || !p.isLocalPlayer() || !p.isInWater() || p.isShiftKeyDown() || p.getAbilities().flying
                || p.isPassenger() || !wearing(p)) {
            return;
        }
        double top = WaveMachineBlockEntity.waveTopAt(p.level(), p.getX(), p.getZ(), p.level().getGameTime() + 1);
        if (Double.isNaN(top)) top = stillTop(p);
        if (Double.isNaN(top)) return;
        Vec3 v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, floatSpeed(p, v.y, top), v.z);
        p.setSwimming(false); // (upright in its ring, not swimming flat)
        p.resetFallDistance();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.skyblocks.swim_ring").withStyle(ChatFormatting.GRAY));
    }
}
