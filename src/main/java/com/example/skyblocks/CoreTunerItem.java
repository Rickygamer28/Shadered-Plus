package com.example.skyblocks;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The core tuner: links power cores wirelessly (CoreNetworks), and core monitors to a core. Right-click a core (or its
 * chamber): it's picked; then another core: the two are linked (their networks joined); or a core monitor: it shows the
 * picked core. Sneak + right-click a core: out of its network. Sneak + right-click the air: nothing picked.
 */
public class CoreTunerItem extends Item {
    public CoreTunerItem(Properties properties) {
        super(properties);
    }

    /** The core a right-click lands on: it, or the core of the chamber whose frame it is. */
    @Nullable
    static BlockPos coreAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof PowerCoreBlock) {
            return pos;
        }
        if (state.getBlock() instanceof CoreFrameBlock) {
            return CoreFrameBlock.core(state, level, pos);
        }
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level level = ctx.getLevel();
        Player player = ctx.getPlayer();
        ItemStack stack = ctx.getItemInHand();
        BlockPos clicked = ctx.getClickedPos();
        BlockPos core = coreAt(level, clicked);
        boolean monitor = level.getBlockEntity(clicked) instanceof CoreMonitorBlockEntity;
        if (core == null && !monitor) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide || !(level instanceof ServerLevel sl) || player == null) {
            return InteractionResult.SUCCESS;
        }
        CoreNetworks nets = CoreNetworks.get(sl.getServer());
        GlobalPos picked = stack.get(ModComponents.TUNED_CORE.get());
        if (monitor) {
            if (picked == null) {
                tell(player, "pick_first", ChatFormatting.RED);
            } else if (level.getBlockEntity(clicked) instanceof CoreMonitorBlockEntity m) {
                m.setCore(picked);
                tell(player, "monitor", ChatFormatting.AQUA, where(picked));
                ping(level, clicked, 1.6F);
            }
            return InteractionResult.CONSUME;
        }
        GlobalPos here = GlobalPos.of(level.dimension(), core);
        if (player.isSecondaryUseActive()) {
            if (nets.netOf(here) != null) {
                nets.unlink(here);
                tell(player, "unlinked", ChatFormatting.YELLOW);
                ping(level, core, 0.7F);
            } else {
                tell(player, "not_linked", ChatFormatting.GRAY);
            }
            return InteractionResult.CONSUME;
        }
        if (picked == null || picked.equals(here)) {
            if (picked != null) {
                stack.remove(ModComponents.TUNED_CORE.get());
                tell(player, "cleared", ChatFormatting.GRAY);
            } else {
                stack.set(ModComponents.TUNED_CORE.get(), here);
                tell(player, "picked", ChatFormatting.AQUA);
                ping(level, core, 1.2F);
            }
            return InteractionResult.CONSUME;
        }
        if (CoreNetworks.loaded(sl.getServer(), picked) == null && sl.getServer().getLevel(picked.dimension()) != null
                && sl.getServer().getLevel(picked.dimension()).isLoaded(picked.pos())) {
            stack.remove(ModComponents.TUNED_CORE.get()); // (the picked one's gone)
            tell(player, "gone", ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }
        Integer id = nets.link(picked, here);
        if (id == null) {
            tell(player, "too_many", ChatFormatting.RED, CoreNetworks.MAX_CORES);
        } else {
            stack.remove(ModComponents.TUNED_CORE.get());
            tell(player, "linked", ChatFormatting.GREEN, nets.members(id).size());
            ping(level, core, 1.8F);
            if (level.getBlockEntity(core) instanceof PowerCoreBlockEntity be) {
                be.relinkSoon();
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Sneak + right-click the air: nothing picked. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive() && stack.has(ModComponents.TUNED_CORE.get())) {
            if (!level.isClientSide) {
                stack.remove(ModComponents.TUNED_CORE.get());
                tell(player, "cleared", ChatFormatting.GRAY);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    private static void tell(Player p, String key, ChatFormatting colour, Object... args) {
        p.displayClientMessage(Component.translatable("message.skyblocks.core_tuner." + key, args).withStyle(colour), true);
    }

    private static void ping(Level level, BlockPos pos, float pitch) {
        level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1.0F, pitch);
    }

    public static Component whereOf(GlobalPos p) {
        return where(p);
    }

    static Component where(GlobalPos p) {
        return Component.translatable("message.skyblocks.core_tuner.at", p.pos().getX(), p.pos().getY(), p.pos().getZ(),
                PhotoItem.dimension(p.dimension().location().toString()));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(ModComponents.TUNED_CORE.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        GlobalPos picked = stack.get(ModComponents.TUNED_CORE.get());
        if (picked != null) {
            tooltip.add(Component.translatable("tooltip.skyblocks.core_tuner.picked", where(picked)).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.skyblocks.core_tuner").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.skyblocks.core_tuner.unlink").withStyle(ChatFormatting.GRAY));
    }
}
