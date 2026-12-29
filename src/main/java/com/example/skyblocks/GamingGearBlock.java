package com.example.skyblocks;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * Gaming gear: a PC tower (its fans and the inside behind its glass side lit in shifting colours) or a keyboard and
 * mouse (a colour wave across the keys) - both lit brighter with whatever a Gaming Monitor, Television, Projector or
 * Tablet nearby plays, its bass in the fans, its highs at the keyboard's right. Use either to open the nearest
 * monitor's (or television's) window.
 */
public class GamingGearBlock extends BaseEntityBlock implements BlockSettings {
    public static final MapCodec<GamingGearBlock> TOWER_CODEC = simpleCodec(p -> new GamingGearBlock(p, false));
    public static final MapCodec<GamingGearBlock> KEYBOARD_CODEC = simpleCodec(p -> new GamingGearBlock(p, true));
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    /** The tower's: 10 wide, 15 tall, 12 deep (its front to the north); the keyboard's: a thin slab with the mouse. */
    private static final VoxelShape[] TOWER = shapes(3, 0, 2, 13, 15, 14), KEYBOARD = shapes(0.3, 0, 4, 15, 1.5, 11);
    public final boolean keyboard;
    /** (A PC's:) its monitors' desktop wallpaper - Dusk, Aurora, Synthwave, Starfield, Ocean. */
    public static final net.minecraft.world.level.block.state.properties.IntegerProperty WALLPAPER =
            net.minecraft.world.level.block.state.properties.IntegerProperty.create("wallpaper", 0, 4);

    public GamingGearBlock(Properties properties, boolean keyboard) {
        super(properties);
        this.keyboard = keyboard;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WALLPAPER, 0));
    }

    private static VoxelShape[] shapes(double x0, double y0, double z0, double x1, double y1, double z1) {
        VoxelShape[] out = new VoxelShape[4];
        for (Direction d : Direction.Plane.HORIZONTAL) {
            // (north as given; the others turned about the middle)
            double ax0 = x0, az0 = z0, ax1 = x1, az1 = z1;
            switch (d) {
                case SOUTH -> { ax0 = 16 - x1; ax1 = 16 - x0; az0 = 16 - z1; az1 = 16 - z0; }
                case EAST -> { ax0 = 16 - z1; ax1 = 16 - z0; az0 = x0; az1 = x1; }
                case WEST -> { ax0 = z0; ax1 = z1; az0 = 16 - x1; az1 = 16 - x0; }
                default -> { }
            }
            out[d.get2DDataValue()] = Block.box(ax0, y0, az0, ax1, y1, az1);
        }
        return out;
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return keyboard ? KEYBOARD_CODEC : TOWER_CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WALLPAPER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (keyboard ? KEYBOARD : TOWER)[state.getValue(FACING).get2DDataValue()];
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public java.util.List<net.minecraft.world.level.block.state.properties.Property<?>> settings() {
        return keyboard ? java.util.List.of() : java.util.List.of(WALLPAPER);
    }

    @Override
    public String settingsKey() {
        return "gaming_pc";
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                                  Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        if (!keyboard && stack.is(net.minecraft.world.item.Items.CLOCK)) { // (a PC's settings: its desktop's wallpaper)
            if (level.isClientSide) com.example.skyblocks.client.ClientAccess.openSettings(pos); // (client-only class, never loaded on a server)
            return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        // (a PC's lighting: a dye, that colour - steady; glowstone dust, the next way it lights up)
        boolean dye = stack.getItem() instanceof net.minecraft.world.item.DyeItem, glow = stack.is(net.minecraft.world.item.Items.GLOWSTONE_DUST);
        if (keyboard || !(dye || glow) || !(level.getBlockEntity(pos) instanceof GamingGearBlockEntity pc)) {
            return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            if (dye) {
                pc.setLighting(pc.lightMode() == GamingGearBlockEntity.BREATHING ? GamingGearBlockEntity.BREATHING : GamingGearBlockEntity.FIXED,
                        ((net.minecraft.world.item.DyeItem) stack.getItem()).getDyeColor().getTextureDiffuseColor());
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.DYE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            } else {
                pc.setLighting(pc.lightMode() + 1, pc.lightColour());
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.6F);
            }
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.skyblocks.gaming_pc.light." + pc.lightMode()), true);
        }
        return net.minecraft.world.ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) {
            // (the keyboard: its search; the tower: the monitor's own window - client-only classes, never loaded on a server)
            if (keyboard) {
                com.example.skyblocks.client.ClientAccess.openSearch(pos, false);
            } else {
                com.example.skyblocks.client.ClientAccess.openNearestScreen(pos);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GamingGearBlockEntity(pos, state);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(keyboard ? "tooltip.skyblocks.gaming_keyboard" : "tooltip.skyblocks.gaming_pc").withStyle(ChatFormatting.GRAY));
    }
}
