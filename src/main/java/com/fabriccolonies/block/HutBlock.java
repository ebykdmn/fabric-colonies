package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.ModNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

public class HutBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final HutType hutType;

    public HutBlock(HutType hutType, Properties properties) {
        super(properties);
        this.hutType = hutType;
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.SOUTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    public HutType getHutType() {
        return hutType;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HutBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!(level instanceof ServerLevel serverLevel) || !(placer instanceof ServerPlayer player)) {
            return;
        }
        Direction facing = state.hasProperty(FACING) ? state.getValue(FACING) : Direction.SOUTH;
        ColonyManager manager = ColonyManager.get(serverLevel);
        if (hutType == HutType.TOWN_HALL) {
            if (manager.isTooCloseToExistingColony(pos)) {
                cancelPlacement(serverLevel, pos, player,
                        Component.translatable("message.fabriccolonies.too_close").withStyle(ChatFormatting.RED));
                return;
            }
            ColonyData colony = manager.createColony(
                    player.getUUID(),
                    player.getName().getString(),
                    pos,
                    player.getName().getString() + " Kolonisi",
                    facing
            );
            if (level.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            manager.queueBuildOrder(colony, pos, 1);
            manager.recruitColonist(serverLevel, colony);
            manager.recruitColonist(serverLevel, colony);
            ModNetworking.syncColoniesToWorld(serverLevel);
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.colony_founded", colony.getName(), colony.getRadius())
                    .withStyle(ChatFormatting.GOLD));
        } else {
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) {
                cancelPlacement(serverLevel, pos, player,
                        Component.translatable("message.fabriccolonies.no_colony_here").withStyle(ChatFormatting.RED));
                return;
            }
            HutRecord overlapping = colony.findOverlappingHut(pos, hutType);
            if (overlapping != null) {
                cancelPlacement(serverLevel, pos, player,
                        Component.translatable("message.fabriccolonies.hut_too_close",
                                overlapping.getType().getDisplayName()).withStyle(ChatFormatting.RED));
                return;
            }
            manager.registerHut(colony, pos, hutType, facing);
            if (level.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            manager.queueBuildOrder(colony, pos, 1);
            manager.assignJobs(serverLevel, colony);
            ModNetworking.syncColoniesToWorld(serverLevel);
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.hut_placed", hutType.getDisplayName(), colony.getName())
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    private void cancelPlacement(ServerLevel level, BlockPos pos, ServerPlayer player, Component warning) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        if (!player.getAbilities().instabuild) {
            ItemStack refund = new ItemStack(this.asItem(), 1);
            if (!player.getInventory().add(refund)) {
                Containers.dropItemStack(level, player.getX(), player.getY(), player.getZ(), refund);
            }
        }
        level.playSound(null, pos, SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 0.9f, 1.0f);
        player.sendOverlayMessage(warning);
        player.sendSystemMessage(warning);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof HutBlockEntity hutBe) {
                player.openMenu(hutBe);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
