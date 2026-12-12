package com.fabriccolonies.network;

import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.BuildOrder;
import com.fabriccolonies.colony.ColonyData;
import com.fabriccolonies.colony.ColonyManager;
import com.fabriccolonies.colony.HutRecord;
import com.fabriccolonies.entity.ColonistEntity;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.Map;

public final class ModNetworking {
    private ModNetworking() {}

    public static void registerServer() {
        PayloadTypeRegistry.playC2S().register(HutActionPayload.ID, HutActionPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(HutActionPayload.ID, (payload, context) -> {
            ServerPlayerEntity player = context.player();
            ServerWorld world = player.getServerWorld();
            BlockPos hutPos = payload.hutPos();

            context.server().execute(() -> {
                if (player.squaredDistanceTo(hutPos.getX() + 0.5, hutPos.getY() + 0.5, hutPos.getZ() + 0.5) > 64.0) {
                    return;
                }
                BlockEntity be = world.getBlockEntity(hutPos);
                if (!(be instanceof HutBlockEntity hutBe)) {
                    return;
                }
                ColonyManager manager = ColonyManager.get(world);
                ColonyData colony = hutBe.resolveColony(manager);
                if (colony == null) {
                    player.sendMessage(Text.translatable("message.fabriccolonies.no_colony_here").formatted(Formatting.RED), false);
                    return;
                }

                switch (payload.actionId()) {
                    case HutActionPayload.ACTION_BUILD_OR_UPGRADE -> handleBuildOrUpgrade(world, player, manager, colony, hutPos);
                    case HutActionPayload.ACTION_RECRUIT_COLONIST -> handleRecruit(world, player, manager, colony);
                    case HutActionPayload.ACTION_TOGGLE_FREE_BUILD -> {
                        colony.setFreeBuildMode(!colony.isFreeBuildMode());
                        manager.markDirty();
                        player.sendMessage(Text.translatable(
                                colony.isFreeBuildMode()
                                        ? "message.fabriccolonies.free_build_on"
                                        : "message.fabriccolonies.free_build_off"
                        ).formatted(Formatting.AQUA), false);
                    }
                    case HutActionPayload.ACTION_RECALL_WORKER -> handleRecallWorker(world, player, colony, hutPos);
                    default -> {}
                }
            });
        });
    }

    private static void handleBuildOrUpgrade(ServerWorld world, ServerPlayerEntity player,
                                             ColonyManager manager, ColonyData colony, BlockPos hutPos) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null) return;
        if (!hut.canUpgrade()) {
            player.sendMessage(Text.translatable("message.fabriccolonies.already_max_level").formatted(Formatting.YELLOW), false);
            return;
        }
        int nextLevel = hut.getLevel() + 1;
        BuildOrder order = manager.queueBuildOrder(colony, hutPos, nextLevel);
        if (order == null) return;

        if (colony.isFreeBuildMode()) {
            player.sendMessage(Text.translatable("message.fabriccolonies.build_queued",
                    hut.getType().getDisplayName(), nextLevel).formatted(Formatting.GREEN), false);
        } else {
            Map<Item, Integer> cost = BlueprintGenerator.getMaterialCost(hut.getType(), nextLevel);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Item, Integer> e : cost.entrySet()) {
                if (!sb.isEmpty()) sb.append(", ");
                sb.append(e.getValue()).append("x ").append(e.getKey().getName().getString());
            }
            player.sendMessage(Text.translatable("message.fabriccolonies.build_queued_materials",
                    hut.getType().getDisplayName(), nextLevel, sb.toString()).formatted(Formatting.GREEN), false);
        }
    }

    private static void handleRecruit(ServerWorld world, ServerPlayerEntity player,
                                      ColonyManager manager, ColonyData colony) {
        if (colony.getColonistUuids().size() >= colony.getCitizenCap()) {
            player.sendMessage(Text.translatable("message.fabriccolonies.cap_reached", colony.getCitizenCap())
                    .formatted(Formatting.YELLOW), false);
            return;
        }
        ColonistEntity colonist = manager.recruitColonist(world, colony);
        if (colonist != null) {
            player.sendMessage(Text.translatable("message.fabriccolonies.colonist_joined",
                    colonist.getColonistName(), colony.getName()).formatted(Formatting.GREEN), false);
        }
    }

    private static void handleRecallWorker(ServerWorld world, ServerPlayerEntity player,
                                           ColonyData colony, BlockPos hutPos) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null || hut.getAssignedWorkerUuid() == null) {
            player.sendMessage(Text.translatable("message.fabriccolonies.no_worker_assigned").formatted(Formatting.YELLOW), false);
            return;
        }
        Entity entity = world.getEntity(hut.getAssignedWorkerUuid());
        if (entity instanceof ColonistEntity colonist && colonist.isAlive()) {
            BlockPos dest = hutPos.south();
            colonist.teleport(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5, false);
            player.sendMessage(Text.translatable("message.fabriccolonies.worker_recalled", colonist.getColonistName())
                    .formatted(Formatting.AQUA), false);
        }
    }
}
