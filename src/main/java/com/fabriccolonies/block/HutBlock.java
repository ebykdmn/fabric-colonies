package com.fabriccolonies.block;

import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

public class HutBlock extends BlockWithEntity {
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
        ColonyManager manager = ColonyManager.get(serverWorld);
        if (hutType == HutType.TOWN_HALL) {
            if (manager.isTooCloseToExistingColony(pos)) {
                player.sendMessage(Text.translatable("message.fabriccolonies.too_close").formatted(Formatting.RED), false);
                return;
            }
            ColonyData colony = manager.createColony(
                    player.getUuid(),
                    player.getName().getString(),
                    pos,
                    player.getName().getString() + " Kolonisi"
            );
            if (world.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            // Spawn 2 initial colonists so the settlement springs to life immediately
            manager.recruitColonist(serverWorld, colony);
            manager.recruitColonist(serverWorld, colony);
            player.sendMessage(Text.translatable("message.fabriccolonies.colony_founded", colony.getName(), colony.getRadius())
                    .formatted(Formatting.GOLD), false);
        } else {
            ColonyData colony = manager.findColonyAt(pos);
            if (colony == null) {
                player.sendMessage(Text.translatable("message.fabriccolonies.no_colony_here").formatted(Formatting.RED), false);
                return;
            }
            manager.registerHut(colony, pos, hutType);
            if (world.getBlockEntity(pos) instanceof HutBlockEntity be) {
                be.setColonyId(colony.getId());
            }
            manager.queueBuildOrder(colony, pos, 1);
            manager.assignJobs(serverWorld, colony);
            player.sendMessage(Text.translatable("message.fabriccolonies.hut_placed", hutType.getDisplayName(), colony.getName())
                    .formatted(Formatting.GREEN), false);
        }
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
                    }
                }
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
    }
}
