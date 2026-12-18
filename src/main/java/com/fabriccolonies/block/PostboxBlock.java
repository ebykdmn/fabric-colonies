package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * Colony Postbox / Cargo Chest block (54 slots, full Hopper support).
 * Place anywhere in or near your colony, optionally hook up vanilla Hoppers & chests,
 * drop requested materials inside, and the Courier will automatically deliver them to workers!
 */
public class PostboxBlock extends BlockWithEntity {
    public static final MapCodec<PostboxBlock> CODEC = createCodec(PostboxBlock::new);
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;

    public PostboxBlock(Settings settings) {
        super(settings);
        this.setDefaultState(this.stateManager.getDefaultState().with(FACING, Direction.SOUTH));
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return this.getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new PostboxBlockEntity(pos, state);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (!world.isClient && world instanceof ServerWorld sw) {
            ColonyManager manager = ColonyManager.get(sw);
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) colony = manager.findNearestColony(pos);
            if (colony != null) {
                colony.registerPostbox(pos);
                manager.markDirty();
                if (world.getBlockEntity(pos) instanceof PostboxBlockEntity pbe) {
                    pbe.setColonyId(colony.getId());
                }
                if (placer instanceof PlayerEntity player) {
                    player.sendMessage(Text.translatable("message.fabriccolonies.postbox_linked", colony.getName())
                            .formatted(Formatting.GREEN), false);
                }
            }
        }
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient && world.getBlockEntity(pos) instanceof PostboxBlockEntity pbe) {
            if (world instanceof ServerWorld sw) {
                ColonyManager manager = ColonyManager.get(sw);
                ColonyData colony = pbe.resolveColony(manager);
                if (colony != null) {
                    colony.registerPostbox(pos);
                    manager.markDirty();
                }
            }
            player.openHandledScreen(pbe);
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            if (world.getBlockEntity(pos) instanceof PostboxBlockEntity pbe) {
                ItemScatterer.spawn(world, pos, pbe);
                if (world instanceof ServerWorld sw) {
                    ColonyManager manager = ColonyManager.get(sw);
                    for (ColonyData colony : manager.getAllColonies()) {
                        colony.unregisterPostbox(pos);
                    }
                    manager.markDirty();
                }
            }
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }
}
