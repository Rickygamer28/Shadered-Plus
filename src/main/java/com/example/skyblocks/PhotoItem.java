package com.example.skyblocks;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A photo (CameraItem). Right-click a wall: hung there in a frame; the top of a block: a little frame standing on it. */
public class PhotoItem extends Item {
    public PhotoItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        ModComponents.Photo photo = ctx.getItemInHand().get(ModComponents.PHOTO.get());
        Direction face = ctx.getClickedFace();
        if (photo == null || face == Direction.DOWN) {
            return InteractionResult.PASS;
        }
        Level level = ctx.getLevel();
        BlockPos at = ctx.getClickedPos().relative(face);
        BlockPlaceContext place = new BlockPlaceContext(ctx);
        if (!level.getBlockState(at).canBeReplaced(place)) {
            return InteractionResult.FAIL;
        }
        boolean standing = face == Direction.UP;
        BlockState state = ModBlocks.PHOTO_FRAME.get().defaultBlockState()
                .setValue(PhotoFrameBlock.FACING, standing ? ctx.getHorizontalDirection().getOpposite() : face)
                .setValue(PhotoFrameBlock.STANDING, standing);
        if (!state.canSurvive(level, at)) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            level.setBlock(at, state, Block.UPDATE_ALL);
            if (level.getBlockEntity(at) instanceof PhotoFrameBlockEntity be) {
                be.setPhoto(photo, caption(ctx.getItemInHand()));
            }
            level.playSound(null, at, SoundEvents.PAINTING_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
            Player player = ctx.getPlayer();
            if (player == null || !player.getAbilities().instabuild) {
                ctx.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Who took it and when, where, and through which filter (a photo's tooltip, and under it in an album). */
    public static void details(ModComponents.Photo photo, List<Component> out) {
        out.add(Component.translatable("tooltip.skyblocks.photo.by", photo.by(), photo.day()).withStyle(ChatFormatting.GRAY));
        if (!photo.dim().isEmpty()) {
            out.add(Component.translatable("tooltip.skyblocks.photo.where", photo.where().getX(), photo.where().getY(), photo.where().getZ(),
                    dimension(photo.dim())).withStyle(ChatFormatting.GRAY));
        }
        if (photo.filter() != PhotoFilters.NONE) {
            out.add(Component.translatable("tooltip.skyblocks.photo.filter", Component.translatable(PhotoFilters.key(photo.filter())))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** A dimension's name: the three of the game's own by name, any other from its id ("the_nether" style: "The Nether"). */
    public static Component dimension(String id) {
        return switch (id) {
            case "minecraft:overworld" -> Component.translatable("dimension.skyblocks.overworld");
            case "minecraft:the_nether" -> Component.translatable("dimension.skyblocks.the_nether");
            case "minecraft:the_end" -> Component.translatable("dimension.skyblocks.the_end");
            default -> {
                String path = id.substring(id.indexOf(':') + 1);
                StringBuilder name = new StringBuilder();
                for (String word : path.split("[_/]")) {
                    if (!word.isEmpty()) {
                        name.append(name.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
                    }
                }
                yield Component.literal(name.toString());
            }
        };
    }

    /** A photo's caption: its name, if it's been given one (an anvil, or in an album); "" if not. */
    public static String caption(ItemStack stack) {
        Component name = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        return name == null ? "" : name.getString();
    }

    /** The photo given caption {@code text} (blank: none). */
    public static void setCaption(ItemStack stack, String text) {
        String t = text.strip();
        if (t.length() > MAX_CAPTION) {
            t = t.substring(0, MAX_CAPTION);
        }
        if (t.isEmpty()) {
            stack.remove(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        } else {
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(t));
        }
    }

    public static final int MAX_CAPTION = 40;

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ModComponents.Photo photo = stack.get(ModComponents.PHOTO.get());
        if (photo != null) {
            details(photo, tooltip);
        }
        tooltip.add(Component.translatable("tooltip.skyblocks.photo").withStyle(ChatFormatting.GRAY));
    }
}
