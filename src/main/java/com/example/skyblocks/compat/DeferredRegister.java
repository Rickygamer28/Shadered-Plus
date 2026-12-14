package com.example.skyblocks.compat;

import java.util.Collection;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;

/** 1.21's DeferredRegister (and its Blocks / Items kinds), on Forge's (for the code ported from 1.21.1). */
public class DeferredRegister<T> {
    protected final net.minecraftforge.registries.DeferredRegister<T> forge;
    protected final String modid;

    protected DeferredRegister(ResourceKey<? extends Registry<T>> registry, String modid) {
        forge = net.minecraftforge.registries.DeferredRegister.create(registry, modid);
        this.modid = modid;
    }

    public static <T> DeferredRegister<T> create(ResourceKey<? extends Registry<T>> registry, String modid) {
        return new DeferredRegister<>(registry, modid);
    }

    public static Blocks createBlocks(String modid) {
        return new Blocks(modid);
    }

    public static Items createItems(String modid) {
        return new Items(modid);
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Supplier<? extends I> sup) {
        return new DeferredHolder<>(forge.register(name, sup));
    }

    public <I extends T> DeferredHolder<T, I> register(String name, Function<net.minecraft.resources.ResourceLocation, ? extends I> f) {
        net.minecraft.resources.ResourceLocation id = new net.minecraft.resources.ResourceLocation(modid, name);
        return new DeferredHolder<>(forge.register(name, () -> f.apply(id)));
    }

    public void register(IEventBus bus) {
        forge.register(bus);
    }

    public Collection<RegistryObject<T>> getEntries() {
        return forge.getEntries();
    }

    public net.minecraftforge.registries.DeferredRegister<T> forge() {
        return forge;
    }

    public static final class Blocks extends DeferredRegister<Block> {
        Blocks(String modid) {
            super(Registries.BLOCK, modid);
        }

        @Override
        public <I extends Block> DeferredBlock<I> register(String name, Supplier<? extends I> sup) {
            return new DeferredBlock<>(forge.register(name, sup));
        }

        public <B extends Block> DeferredBlock<B> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends B> f, BlockBehaviour.Properties props) {
            return new DeferredBlock<>(forge.register(name, () -> f.apply(props)));
        }

        public <B extends Block> DeferredBlock<B> registerBlock(String name, Function<BlockBehaviour.Properties, ? extends B> f) {
            return registerBlock(name, f, BlockBehaviour.Properties.of());
        }

        public DeferredBlock<Block> registerSimpleBlock(String name, BlockBehaviour.Properties props) {
            return registerBlock(name, Block::new, props);
        }

        public DeferredBlock<Block> registerSimpleBlock(String name) {
            return registerSimpleBlock(name, BlockBehaviour.Properties.of());
        }
    }

    public static final class Items extends DeferredRegister<Item> {
        Items(String modid) {
            super(Registries.ITEM, modid);
        }

        @Override
        public <I extends Item> DeferredItem<I> register(String name, Supplier<? extends I> sup) {
            return new DeferredItem<>(forge.register(name, sup));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> f, Item.Properties props) {
            return new DeferredItem<>(forge.register(name, () -> f.apply(props)));
        }

        public <I extends Item> DeferredItem<I> registerItem(String name, Function<Item.Properties, ? extends I> f) {
            return registerItem(name, f, new Item.Properties());
        }

        public DeferredItem<Item> registerSimpleItem(String name, Item.Properties props) {
            return registerItem(name, Item::new, props);
        }

        public DeferredItem<Item> registerSimpleItem(String name) {
            return registerSimpleItem(name, new Item.Properties());
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(String name, Supplier<? extends Block> block, Item.Properties props) {
            return new DeferredItem<>(forge.register(name, () -> new BlockItem(block.get(), props)));
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(String name, Supplier<? extends Block> block) {
            return registerSimpleBlockItem(name, block, new Item.Properties());
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(DeferredBlock<?> block, Item.Properties props) {
            return registerSimpleBlockItem(block.getId().getPath(), block, props);
        }

        public DeferredItem<BlockItem> registerSimpleBlockItem(DeferredBlock<?> block) {
            return registerSimpleBlockItem(block, new Item.Properties());
        }
    }
}
