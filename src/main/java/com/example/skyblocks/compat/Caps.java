package com.example.skyblocks.compat;

import com.example.skyblocks.SkyBlocksMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

/**
 * 1.21's block capabilities on 1.20.1: what 1.21 registers for a block entity type (registerBlockEntity) is attached to
 * each block entity of it here (AttachCapabilitiesEvent), and {@link #get} looks one up as 1.21's level.getCapability.
 */
@Mod.EventBusSubscriber(modid = SkyBlocksMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Caps {
    private record Reg<B extends BlockEntity, T>(Capability<T> cap, BiFunction<B, Direction, T> getter) {}

    private static final Map<BlockEntityType<?>, List<Reg<?, ?>>> REGS = new HashMap<>();
    private static final ResourceLocation KEY = new ResourceLocation(SkyBlocksMod.MOD_ID, "caps");

    private Caps() {}

    /** (1.21: RegisterCapabilitiesEvent.registerBlockEntity) */
    public static <B extends BlockEntity, T> void registerBlockEntity(Capabilities.BlockCap<T> cap, BlockEntityType<B> type, BiFunction<B, Direction, T> getter) {
        REGS.computeIfAbsent(type, k -> new ArrayList<>()).add(new Reg<>(cap.forge(), getter));
    }

    @SubscribeEvent
    public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        BlockEntity be = event.getObject();
        List<Reg<?, ?>> regs = REGS.get(be.getType());
        if (regs == null) {
            return;
        }
        event.addCapability(KEY, new ICapabilityProvider() {
            @SuppressWarnings({"unchecked", "rawtypes"})
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
                for (Reg reg : regs) {
                    if (reg.cap() == cap) {
                        Object v = reg.getter().apply(be, side);
                        return v == null ? LazyOptional.empty() : LazyOptional.of(() -> v).cast();
                    }
                }
                return LazyOptional.empty();
            }
        });
    }

    /** (1.21: level.getCapability(Capabilities.X.BLOCK, pos, side)) */
    @Nullable
    public static <T> T get(Level level, Capabilities.BlockCap<T> cap, BlockPos pos, @Nullable Direction side) {
        BlockEntity be = level.getBlockEntity(pos);
        return be == null ? null : be.getCapability(cap.forge(), side).resolve().orElse(null);
    }

    @Nullable
    public static <T> T get(Level level, Capabilities.BlockCap<T> cap, BlockPos pos, @Nullable Object state, @Nullable BlockEntity be, @Nullable Direction side) {
        if (be == null) be = level.getBlockEntity(pos);
        return be == null ? null : be.getCapability(cap.forge(), side).resolve().orElse(null);
    }
}
