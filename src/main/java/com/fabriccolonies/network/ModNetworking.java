package com.fabriccolonies.network;

import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.block.HutBlockEntity;
import com.fabriccolonies.colony.*;
import com.fabriccolonies.entity.ColonistEntity;
import com.fabriccolonies.registry.ModBlocks;
import com.fabriccolonies.registry.ModItems;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ModNetworking {
    private ModNetworking() {}

    public static void registerServer() {
        PayloadTypeRegistry.serverboundPlay().register(HutActionPayload.TYPE, HutActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(AssignColonistPayload.TYPE, AssignColonistPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(ColonySyncPayload.TYPE, ColonySyncPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenManagementPayload.TYPE, OpenManagementPayload.CODEC);

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> syncColoniesToPlayer(handler.player)));

        ServerPlayNetworking.registerGlobalReceiver(HutActionPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ServerLevel world = player.level();
            BlockPos hutPos = payload.hutPos();

            context.server().execute(() -> {
                if (player.distanceToSqr(hutPos.getX() + 0.5, hutPos.getY() + 0.5, hutPos.getZ() + 0.5) > 64.0) {
                    return;
                }
                BlockEntity be = world.getBlockEntity(hutPos);
                if (!(be instanceof HutBlockEntity hutBe)) return;

                ColonyManager manager = ColonyManager.get(world);
                ColonyData colony = hutBe.resolveColony(manager);
                if (colony == null) {
                    player.sendSystemMessage(Component.translatable("message.fabriccolonies.no_colony_here").withStyle(ChatFormatting.RED));
                    return;
                }

                switch (payload.actionId()) {
                    case HutActionPayload.ACTION_BUILD_OR_UPGRADE -> handleBuildOrUpgrade(world, player, manager, colony, hutPos);
                    case HutActionPayload.ACTION_RECRUIT_COLONIST -> handleRecruit(world, player, manager, colony);
                    case HutActionPayload.ACTION_TOGGLE_FREE_BUILD -> {
                        colony.setFreeBuildMode(!colony.isFreeBuildMode());
                        manager.setDirty();
                        player.sendSystemMessage(Component.translatable(
                                colony.isFreeBuildMode()
                                        ? "message.fabriccolonies.free_build_on"
                                        : "message.fabriccolonies.free_build_off"
                        ).withStyle(ChatFormatting.AQUA));
                    }
                    case HutActionPayload.ACTION_RECALL_WORKER -> handleRecallWorker(world, player, colony, hutPos);
                    case HutActionPayload.ACTION_CYCLE_THEME -> {
                        ColonyTheme next = colony.getTheme().next();
                        colony.setTheme(next);
                        manager.setDirty();
                        player.sendSystemMessage(Component.translatable("message.fabriccolonies.theme_changed", next.getDisplayName())
                                .withStyle(ChatFormatting.AQUA));
                    }
                    case HutActionPayload.ACTION_TOGGLE_ESCORT -> {
                        HutRecord guardHut = colony.getHut(hutPos);
                        if (guardHut != null) {
                            guardHut.setEscortMiner(!guardHut.isEscortMiner());
                            manager.setDirty();
                            player.sendSystemMessage(Component.translatable(
                                    guardHut.isEscortMiner()
                                            ? "message.fabriccolonies.escort_miner_on"
                                            : "message.fabriccolonies.escort_miner_off"
                            ).withStyle(ChatFormatting.AQUA));
                        }
                    }
                    case HutActionPayload.ACTION_OPEN_REQUESTS ->
                            sendManagementPayload(world, player, colony, hutPos, OpenManagementPayload.MODE_REQUESTS);
                    case HutActionPayload.ACTION_OPEN_ASSIGNMENTS -> {
                        HutType ht = hutBe.getHutType();
                        int mode = switch (ht) {
                            case GUARD_TOWER -> OpenManagementPayload.MODE_GUARD_ASSIGN;
                            case MINER -> OpenManagementPayload.MODE_MINE_ASSIGN;
                            case LUMBERJACK -> OpenManagementPayload.MODE_LUMBER_ASSIGN;
                            case HERDER -> OpenManagementPayload.MODE_HERDER_ASSIGN;
                            default -> OpenManagementPayload.MODE_REQUESTS;
                        };
                        sendManagementPayload(world, player, colony, hutPos, mode);
                    }
                    case HutActionPayload.ACTION_RECRUIT_FOR_HUT -> handleRecruitForHut(world, player, manager, colony, hutPos);
                    case HutActionPayload.ACTION_GIVE_MARKER -> handleGiveMarker(player, hutBe.getHutType());
                    case HutActionPayload.ACTION_OPEN_STATS ->
                            sendManagementPayload(world, player, colony, hutPos, OpenManagementPayload.MODE_STATS);
                    case HutActionPayload.ACTION_GIVE_POSTBOX -> handleGivePostbox(player);
                    case HutActionPayload.ACTION_OPEN_CITIZENS ->
                            sendManagementPayload(world, player, colony, hutPos, OpenManagementPayload.MODE_CITIZENS);
                    default -> {
                        if (payload.actionId() >= HutActionPayload.ACTION_SET_THEME_BASE
                                && payload.actionId() < HutActionPayload.ACTION_SET_THEME_BASE + ColonyTheme.values().length) {
                            ColonyTheme selected = ColonyTheme.values()[payload.actionId() - HutActionPayload.ACTION_SET_THEME_BASE];
                            colony.setTheme(selected);
                            manager.setDirty();
                            player.sendSystemMessage(Component.translatable("message.fabriccolonies.theme_changed", selected.getDisplayName())
                                    .withStyle(ChatFormatting.AQUA));
                        }
                    }
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(AssignColonistPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            ServerLevel world = player.level();
            BlockPos hutPos = payload.hutPos();

            context.server().execute(() -> {
                BlockEntity be = world.getBlockEntity(hutPos);
                if (!(be instanceof HutBlockEntity hutBe)) return;
                ColonyManager manager = ColonyManager.get(world);
                ColonyData colony = hutBe.resolveColony(manager);
                if (colony == null) return;

                switch (payload.opType()) {
                    case AssignColonistPayload.OP_SET_GUARD_TARGET -> {
                        Entity e = world.getEntity(payload.colonistUuid());
                        if (e instanceof ColonistEntity guard && guard.isAlive() && guard.getJob() == ColonistJob.GUARD) {
                            UUID target = OpenManagementPayload.ZERO_UUID.equals(payload.targetUuid())
                                    ? null
                                    : payload.targetUuid();
                            guard.setProtectTargetUuid(target);
                            if (target != null) {
                                colony.resolveRequest(target, "request.fabriccolonies.guard_escort");
                            }
                            manager.setDirty();
                        }
                    }
                    case AssignColonistPayload.OP_SET_WORKER_ZONE -> {
                        Entity e = world.getEntity(payload.colonistUuid());
                        if (e instanceof ColonistEntity worker && worker.isAlive()) {
                            worker.setAssignedZoneId(payload.zoneId());
                            if (payload.zoneId() > 0) {
                                colony.resolveRequest(worker.getUUID(), "request.fabriccolonies.mine_zone");
                            }
                            manager.setDirty();
                        }
                    }
                    case AssignColonistPayload.OP_CLEAR_RESOLVED_REQUESTS -> {
                        colony.clearResolvedRequests();
                        manager.setDirty();
                    }
                    case AssignColonistPayload.OP_TOGGLE_WORK_SOLO -> {
                        Entity e = world.getEntity(payload.colonistUuid());
                        if (e instanceof ColonistEntity worker && worker.isAlive()) {
                            worker.setWorkWithoutGuard(!worker.isWorkWithoutGuard());
                            if (worker.isWorkWithoutGuard()) {
                                colony.resolveRequest(worker.getUUID(), "request.fabriccolonies.guard_escort");
                            }
                            manager.setDirty();
                        }
                    }
                    case AssignColonistPayload.OP_DELETE_ZONE -> {
                        if (colony.removeWorkZone(payload.zoneId())) {
                            for (UUID uuid : colony.getColonistUuids()) {
                                Entity e = world.getEntity(uuid);
                                if (e instanceof ColonistEntity c && c.getAssignedZoneId() == payload.zoneId()) {
                                    c.setAssignedZoneId(0);
                                }
                            }
                            manager.setDirty();
                            syncColoniesToWorld(world);
                        }
                    }
                    case AssignColonistPayload.OP_CLEAR_DEATH_RECORDS -> {
                        colony.clearDeathRecords();
                        manager.setDirty();
                    }
                    case AssignColonistPayload.OP_RECALL_CITIZEN -> {
                        Entity e = world.getEntity(payload.colonistUuid());
                        if (e instanceof ColonistEntity target && target.isAlive()) {
                            HutRecord anchorHut = colony.getHut(hutPos);
                            BlockPos dest = findSafeRecallPos(world, anchorHut != null ? anchorHut.getFrontPos(2) : hutPos.south(2), player.blockPosition());
                            target.getNavigation().stop();
                            target.teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
                            world.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                                    dest.getX() + 0.5, dest.getY() + 1.2, dest.getZ() + 0.5, 8, 0.3, 0.4, 0.3, 0.04);
                            player.sendSystemMessage(Component.translatable("message.fabriccolonies.worker_recalled", target.getColonistName())
                                    .withStyle(ChatFormatting.AQUA));
                        }
                    }
                    case AssignColonistPayload.OP_CHANGE_JOB -> {
                        Entity e = world.getEntity(payload.colonistUuid());
                        int ord = payload.zoneId();
                        ColonistJob[] allJobs = ColonistJob.values();
                        if (e instanceof ColonistEntity worker && worker.isAlive() && ord >= 0 && ord < allJobs.length) {
                            ColonistJob newJob = allJobs[ord];
                            if (manager.changeColonistJob(world, colony, worker, newJob)) {
                                player.sendSystemMessage(Component.translatable("message.fabriccolonies.job_changed",
                                        worker.getColonistName(), newJob.getDisplayName()).withStyle(ChatFormatting.GREEN));
                            }
                        }
                    }
                    case AssignColonistPayload.OP_CYCLE_MINE_MODE -> {
                        WorkZone z = colony.getWorkZoneById(payload.zoneId());
                        if (z != null && z.isMine()) {
                            z.cycleMineMode();
                            if (z.getMineMode() == WorkZone.MINE_MODE_STAIRS && z.getMineDepth() < 16) {
                                z.setMineDepth(32);
                            } else if (z.getMineMode() == WorkZone.MINE_MODE_QUARRY && z.getMineDepth() > 16) {
                                z.setMineDepth(8);
                            } else if (z.getMineMode() == WorkZone.MINE_MODE_TUNNEL && z.getMineDepth() > 32) {
                                z.setMineDepth(16);
                            }
                            manager.setDirty();
                        }
                    }
                    case AssignColonistPayload.OP_MINE_DEPTH_MINUS -> {
                        WorkZone z = colony.getWorkZoneById(payload.zoneId());
                        if (z != null && z.isMine()) {
                            int step = (z.getMineMode() == WorkZone.MINE_MODE_STAIRS) ? 8 : 4;
                            z.adjustMineDepth(-step);
                            manager.setDirty();
                        }
                    }
                    case AssignColonistPayload.OP_MINE_DEPTH_PLUS -> {
                        WorkZone z = colony.getWorkZoneById(payload.zoneId());
                        if (z != null && z.isMine()) {
                            int step = (z.getMineMode() == WorkZone.MINE_MODE_STAIRS) ? 8 : 4;
                            z.adjustMineDepth(step);
                            manager.setDirty();
                        }
                    }
                    default -> {
                        int op = payload.opType();
                        if (op >= AssignColonistPayload.OP_PASTURE_KEEP_BASE && op < AssignColonistPayload.OP_PASTURE_KEEP_BASE + 8) {
                            WorkZone z = colony.getWorkZoneById(payload.zoneId());
                            if (z != null && z.isPasture()) {
                                int offset = op - AssignColonistPayload.OP_PASTURE_KEEP_BASE;
                                int speciesIdx = offset / 2;
                                int delta = (offset % 2 == 1) ? 1 : -1;
                                z.adjustKeepForSpecies(speciesIdx, delta);
                                manager.setDirty();
                            }
                        }
                    }
                }

                // Refresh the currently open management screen live!
                sendManagementPayload(world, player, colony, hutPos, payload.returnMode());
            });
        });
    }

    public static void sendManagementPayload(ServerLevel world, ServerPlayer player, ColonyData colony, BlockPos hutPos, int mode) {
        // Close any open Hut container menu on server+client before switching to ColonyManagementScreen
        // so stale 63-slot HutScreenHandler updates can NEVER collide with CreativeModeInventoryScreen (46 slots)!
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        List<OpenManagementPayload.ColonistEntry> cols = new ArrayList<>();
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = world.getEntity(uuid);
            if (e instanceof ColonistEntity c && c.isAlive()) {
                cols.add(new OpenManagementPayload.ColonistEntry(
                        c.getUUID(),
                        c.getColonistName(),
                        c.getJob().getId(),
                        c.getProtectTargetUuid() != null ? c.getProtectTargetUuid() : OpenManagementPayload.ZERO_UUID,
                        c.getAssignedZoneId(),
                        c.isWorkWithoutGuard(),
                        c.getSkillLevel(),
                        c.getActivityKey(),
                        Math.round(c.getHealth()),
                        Math.round(c.getMaxHealth()),
                        c.getHunger(),
                        c.countBackpackOccupiedSlots(),
                        c.blockPosition().immutable()
                ));
            }
        }
        List<OpenManagementPayload.ZoneEntry> zones = new ArrayList<>();
        for (WorkZone z : colony.getWorkZones()) {
            zones.add(new OpenManagementPayload.ZoneEntry(
                    z.getId(), z.getDisplayNumber(), z.getKind(), z.getCenter(), z.getRadius(),
                    z.getKeepCows(), z.getKeepSheep(), z.getKeepPigs(), z.getKeepChickens(),
                    z.getMineMode(), z.getMineDepth(), z.isMineVertical(), z.getFacing().getName()));
        }
        List<OpenManagementPayload.RequestEntry> reqs = new ArrayList<>();
        for (ColonyRequest r : colony.getRequests()) {
            reqs.add(new OpenManagementPayload.RequestEntry(
                    r.getId(), r.getColonistName(), r.getJobId(), r.getRequestKey(), r.getDetail(), r.isResolved()));
        }
        List<OpenManagementPayload.DeathEntry> deaths = new ArrayList<>();
        for (DeathRecord d : colony.getDeathRecords()) {
            deaths.add(new OpenManagementPayload.DeathEntry(
                    d.getColonistName(), d.getJobId(), d.getSkillLevel(), d.getDeathPos(), d.getCause(), d.getWorldDay()));
        }
        List<String> availableJobIds = new ArrayList<>();
        availableJobIds.add(ColonistJob.UNEMPLOYED.getId());
        for (ColonistJob j : ColonistJob.values()) {
            if (j == ColonistJob.UNEMPLOYED) continue;
            for (HutRecord h : colony.getHuts().values()) {
                if (h.getType().needsWorker() && h.getType().getJob() == j) {
                    availableJobIds.add(j.getId());
                    break;
                }
            }
        }
        ServerPlayNetworking.send(player, new OpenManagementPayload(
                mode, hutPos, colony.getName(), cols, zones, reqs, deaths, colony.getPostboxPositions().size(), availableJobIds));
    }

    public static ColonySyncPayload buildSyncPayload(ServerLevel world) {
        ColonyManager manager = ColonyManager.get(world);
        List<ColonySyncPayload.HutEntry> huts = new ArrayList<>();
        List<ColonySyncPayload.ColonyArea> areas = new ArrayList<>();
        List<ColonySyncPayload.WorkZoneEntry> zones = new ArrayList<>();
        for (ColonyData colony : manager.getAllColonies()) {
            areas.add(new ColonySyncPayload.ColonyArea(colony.getTownHallPos(), colony.getRadius()));
            for (HutRecord hut : colony.getHuts().values()) {
                huts.add(new ColonySyncPayload.HutEntry(hut.getPos(), hut.getType().getBlockId(), hut.getType().getFootprintSize()));
                if (hut.getWorkAreaPos() != null) {
                    zones.add(new ColonySyncPayload.WorkZoneEntry(hut.getWorkAreaPos(), hut.getWorkAreaRadius(), hut.getType().getBlockId()));
                }
            }
            for (WorkZone z : colony.getWorkZones()) {
                String typeId = z.isLumber() ? HutType.LUMBERJACK.getBlockId()
                        : (z.isPond() ? HutType.FISHERMAN.getBlockId()
                        : (z.isPasture() ? HutType.HERDER.getBlockId() : HutType.MINER.getBlockId()));
                zones.add(new ColonySyncPayload.WorkZoneEntry(z.getCenter(), z.getRadius(), typeId));
            }
        }
        return new ColonySyncPayload(huts, areas, zones);
    }

    public static void syncColoniesToPlayer(ServerPlayer player) {
        if (player == null || player.level() == null) return;
        ServerPlayNetworking.send(player, buildSyncPayload(player.level()));
    }

    public static void syncColoniesToWorld(ServerLevel world) {
        ColonySyncPayload payload = buildSyncPayload(world);
        for (ServerPlayer player : world.players()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static void handleBuildOrUpgrade(ServerLevel world, ServerPlayer player,
                                             ColonyManager manager, ColonyData colony, BlockPos hutPos) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null) return;
        if (!hut.canUpgrade()) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.already_max_level").withStyle(ChatFormatting.YELLOW));
            return;
        }
        int nextLevel = hut.getLevel() + 1;
        BuildOrder order = manager.queueBuildOrder(colony, hutPos, nextLevel);
        if (order == null) return;

        if (colony.isFreeBuildMode()) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.build_queued",
                    hut.getType().getDisplayName(), nextLevel).withStyle(ChatFormatting.GREEN));
        } else {
            Map<Item, Integer> cost = BlueprintGenerator.getMaterialCost(hut.getType(), nextLevel);
            StringBuilder sb = new StringBuilder();
            for (Map.Entry<Item, Integer> e : cost.entrySet()) {
                if (!sb.isEmpty()) sb.append(", ");
                sb.append(e.getValue()).append("x ").append(e.getKey().getName(e.getKey().getDefaultInstance()).getString());
            }
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.build_queued_materials",
                    hut.getType().getDisplayName(), nextLevel, sb.toString()).withStyle(ChatFormatting.GREEN));
        }
    }

    private static void handleRecruit(ServerLevel world, ServerPlayer player,
                                      ColonyManager manager, ColonyData colony) {
        if (colony.getColonistUuids().size() >= colony.getCitizenCap()) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.cap_reached", colony.getCitizenCap())
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        ColonistEntity colonist = manager.recruitColonist(world, colony);
        if (colonist != null) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.colonist_joined",
                    colonist.getColonistName(), colony.getName()).withStyle(ChatFormatting.GREEN));
        }
    }

    private static void handleRecruitForHut(ServerLevel world, ServerPlayer player,
                                            ColonyManager manager, ColonyData colony, BlockPos hutPos) {
        ColonistEntity worker = manager.recruitOrPromoteForHut(world, colony, hutPos);
        if (worker == null) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.cap_reached", colony.getCitizenCap())
                    .withStyle(ChatFormatting.YELLOW));
            return;
        }
        player.sendSystemMessage(Component.translatable("message.fabriccolonies.worker_recruited_job",
                worker.getColonistName(), worker.getJob().getDisplayName()).withStyle(ChatFormatting.GREEN));
    }

    private static void handleGiveMarker(ServerPlayer player, HutType hutType) {
        ItemStack marker = switch (hutType) {
            case MINER -> new ItemStack(ModItems.MINE_MARKER);
            case LUMBERJACK -> new ItemStack(ModItems.LUMBER_MARKER);
            case FISHERMAN -> new ItemStack(ModItems.POND_MARKER);
            case HERDER -> new ItemStack(ModItems.PASTURE_MARKER);
            default -> ItemStack.EMPTY;
        };
        if (marker.isEmpty()) return;
        Component markerName = marker.getHoverName().copy();
        if (!player.getInventory().add(marker)) {
            Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), marker);
        }
        player.sendSystemMessage(Component.translatable("message.fabriccolonies.marker_given", markerName)
                .withStyle(ChatFormatting.AQUA));
    }

    private static void handleGivePostbox(ServerPlayer player) {
        ItemStack postboxes = new ItemStack(ModBlocks.POSTBOX, 2);
        if (!player.getInventory().add(postboxes)) {
            Containers.dropItemStack(player.level(), player.getX(), player.getY(), player.getZ(), postboxes);
        }
        player.sendSystemMessage(Component.translatable("message.fabriccolonies.postbox_given").withStyle(ChatFormatting.AQUA));
    }

    private static BlockPos findSafeRecallPos(ServerLevel world, BlockPos preferred, BlockPos fallback) {
        int[][] offsets = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, -1}};
        for (int[] off : offsets) {
            for (int dy = 0; dy <= 2; dy++) {
                BlockPos cand = preferred.offset(off[0], dy, off[1]);
                if (world.getBlockState(cand).getCollisionShape(world, cand).isEmpty()
                        && world.getBlockState(cand.above()).getCollisionShape(world, cand.above()).isEmpty()
                        && !world.getBlockState(cand.below()).getCollisionShape(world, cand.below()).isEmpty()) {
                    return cand;
                }
            }
        }
        return fallback;
    }

    private static void handleRecallWorker(ServerLevel world, ServerPlayer player,
                                           ColonyData colony, BlockPos hutPos) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.no_worker_assigned").withStyle(ChatFormatting.YELLOW));
            return;
        }
        List<ColonistEntity> targets = new ArrayList<>();
        for (UUID uuid : colony.getColonistUuids()) {
            Entity entity = world.getEntity(uuid);
            if (entity instanceof ColonistEntity c && c.isAlive()) {
                if (uuid.equals(hut.getAssignedWorkerUuid()) || hutPos.equals(c.getWorkHutPos())) {
                    targets.add(c);
                }
            }
        }
        if (targets.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.no_worker_assigned").withStyle(ChatFormatting.YELLOW));
            return;
        }
        BlockPos dest = findSafeRecallPos(world, hut.getFrontPos(2), player.blockPosition());
        for (ColonistEntity colonist : targets) {
            colonist.getNavigation().stop();
            colonist.teleportTo(dest.getX() + 0.5, dest.getY(), dest.getZ() + 0.5);
            world.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    dest.getX() + 0.5, dest.getY() + 1.2, dest.getZ() + 0.5, 8, 0.3, 0.4, 0.3, 0.04);
            player.sendSystemMessage(Component.translatable("message.fabriccolonies.worker_recalled", colonist.getColonistName())
                    .withStyle(ChatFormatting.AQUA));
        }
    }
}
