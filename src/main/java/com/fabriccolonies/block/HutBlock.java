package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.network.ModNetworking;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Formatting;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class HutBlock extends BlockWithEntity {
    public static final DirectionProperty FACING = Properties.HORIZONTAL_FACING;

    public static final MapCodec<HutBlock> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(
                    Codec.STRING.fieldOf("hut_type").forGetter(b -> b.hutType.getBlockId()),
                    createSettingsCodec()
            ).apply(instance, (typeId, settings) -> new HutBlock(HutType.byId(typeId), settings))
    );

    private final HutType hutType;

    public HutBlock(HutType hutType, Settings settings) {
        super(settings);
        this.hutType = hutType;
        this.setDefaultState(this.stateManager.getDefaultState().with(FACING, Direction.SOUTH));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        // Door faces the player placing the hut block!
        return this.getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, BlockRotation rotation) {
        return state.with(FACING, rotation.rotate(state.get(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, BlockMirror mirror) {
        return state.rotate(mirror.getRotation(state.get(FACING)));
    }

    public HutType getHutType() {
        return hutType;
    }

    @Override
    protected MapCodec<? extends BlockWithEntity> getCodec() {
        return CODEC;
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new HutBlockEntity(pos, state);
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (!(world instanceof ServerWorld serverWorld) || !(placer instanceof ServerPlayerEntity player)) {
            return;
        }
        Direction facing = state.contains(FACING) ? state.get(FACING) : Direction.SOUTH;
        ColonyManager manager = ColonyManager.get(serverWorld);
        if (hutType == HutType.TOWN_HALL) {
            if (manager.isTooCloseToExistingColony(pos)) {
                cancelPlacement(serverWorld, pos, player, itemStack,
                        Text.translatable("message.fabriccolonies.too_close").formatted(Formatting.RED));
                return;
            }
            ColonyData colony = manager.createColony(
                    player.getUuid(),
                    player.getName().getString(),
                    pos,
                    player.getName().getString() + " Kolonisi",
                    facing
            );
            if (world.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            manager.queueBuildOrder(colony, pos, 1);
            // Spawn 2 initial colonists so the settlement springs to life immediately
            manager.recruitColonist(serverWorld, colony);
            manager.recruitColonist(serverWorld, colony);
            ModNetworking.syncColoniesToWorld(serverWorld);
            player.sendMessage(Text.translatable("message.fabriccolonies.colony_founded", colony.getName(), colony.getRadius())
                    .formatted(Formatting.GOLD), false);
        } else {
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) {
                cancelPlacement(serverWorld, pos, player, itemStack,
                        Text.translatable("message.fabriccolonies.no_colony_here").formatted(Formatting.RED));
                return;
            }
            HutRecord overlapping = colony.findOverlappingHut(pos, hutType);
            if (overlapping != null) {
                cancelPlacement(serverWorld, pos, player, itemStack,
                        Text.translatable("message.fabriccolonies.hut_too_close",
                                overlapping.getType().getDisplayName()).formatted(Formatting.RED));
                return;
            }
            manager.registerHut(colony, pos, hutType, facing);
            if (world.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            manager.queueBuildOrder(colony, pos, 1);
            manager.assignJobs(serverWorld, colony);
            ModNetworking.syncColoniesToWorld(serverWorld);
            player.sendMessage(Text.translatable("message.fabriccolonies.hut_placed", hutType.getDisplayName(), colony.getName())
                    .formatted(Formatting.GREEN), false);
        }
    }

    private void cancelPlacement(ServerWorld world, BlockPos pos, ServerPlayerEntity player, ItemStack placedStack, Text warning) {
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
        if (!player.getAbilities().creativeMode) {
            ItemStack refund = new ItemStack(this.asItem(), 1);
            if (!player.getInventory().insertStack(refund)) {
                player.dropItem(refund, false);
            }
        }
        world.playSound(null, pos, SoundEvents.ENTITY_VILLAGER_NO, SoundCategory.BLOCKS, 0.9f, 1.0f);
        player.sendMessage(warning, true);
        player.sendMessage(warning, false);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player, BlockHitResult hit) {
        if (!world.isClient) {
            BlockEntity be = world.getBlockEntity(pos);
            if (be instanceof HutBlockEntity hutBe) {
                player.openHandledScreen(hutBe);
            }
        }
        return ActionResult.SUCCESS;
    }

    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            BlockEntity be = world.getBlockEntity(pos);
            if (be instanceof HutBlockEntity hutBe) {
                ItemScatterer.spawn(world, pos, hutBe);
                if (world instanceof ServerWorld serverWorld) {
                    ColonyManager manager = ColonyManager.get(serverWorld);
                    ColonyData colony = hutBe.resolveColony(manager);
                    if (colony != null) {
                        manager.unregisterHut(colony, pos);
                        ModNetworking.syncColoniesToWorld(serverWorld);
                    }
                }
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
    }
}
