package com.fabriccolonies.colony;

import com.fabriccolonies.api.ColonyIntegrationApi;
import com.fabriccolonies.blueprint.BlueprintGenerator;
import com.fabriccolonies.blueprint.ColonyBlueprint;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.entity.ColonistEntity;
import com.fabriccolonies.registry.ModEntities;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.PersistentState;

import java.util.*;

public class ColonyManager extends PersistentState {
    private static final String STATE_KEY = "fabriccolonies_data";
    private static final Type<ColonyManager> TYPE = new Type<>(
            ColonyManager::new,
            ColonyManager::fromNbt,
            null
    );

    private int nextColonyId = 1;
    private final Map<Integer, ColonyData> colonies = new LinkedHashMap<>();
    private int tickCounter = 0;

    public static ColonyManager get(ServerWorld world) {
        return world.getPersistentStateManager().getOrCreate(TYPE, STATE_KEY);
    }

    public Collection<ColonyData> getAllColonies() {
        return Collections.unmodifiableCollection(colonies.values());
    }

    public ColonyData getColony(int id) {
        return colonies.get(id);
    }

    public ColonyData findColonyAt(BlockPos pos) {
        for (ColonyData colony : colonies.values()) {
            if (colony.contains(pos)) {
                return colony;
            }
        }
        return null;
    }

    public ColonyData findNearestColony(BlockPos pos) {
        ColonyData nearest = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ColonyData colony : colonies.values()) {
            double distSq = colony.getTownHallPos().getSquaredDistance(pos);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                nearest = colony;
            }
        }
        return nearest;
    }

    public List<ColonyData> findColoniesByOwner(UUID ownerUuid) {
        List<ColonyData> result = new ArrayList<>();
        for (ColonyData colony : colonies.values()) {
            if (colony.getOwnerUuid().equals(ownerUuid)) {
                result.add(colony);
            }
        }
        return result;
    }

    public boolean isTooCloseToExistingColony(BlockPos pos) {
        int minDist = ColonyConfig.get().minDistanceBetweenColonies;
        double minDistSq = (double) minDist * minDist;
        for (ColonyData colony : colonies.values()) {
            if (colony.getTownHallPos().getSquaredDistance(pos) < minDistSq) {
                return true;
            }
        }
        return false;
    }

    public ColonyData createColony(UUID ownerUuid, String ownerName, BlockPos townHallPos, String name) {
        return createColony(ownerUuid, ownerName, townHallPos, name, net.minecraft.util.math.Direction.SOUTH);
    }

    public ColonyData createColony(UUID ownerUuid, String ownerName, BlockPos townHallPos, String name, net.minecraft.util.math.Direction facing) {
        int id = nextColonyId++;
        String finalName = (name == null || name.isBlank()) ? ownerName + "'s Colony" : name.trim();
        ColonyData colony = new ColonyData(id, finalName, ownerUuid, ownerName, townHallPos);
        colony.getHuts().put(townHallPos.toImmutable(), new HutRecord(townHallPos, HutType.TOWN_HALL, 0, null, facing));
        colonies.put(id, colony);
        markDirty();
        return colony;
    }

    public boolean deleteColony(int id) {
        ColonyData removed = colonies.remove(id);
        if (removed != null) {
            markDirty();
            return true;
        }
        return false;
    }

    public HutRecord registerHut(ColonyData colony, BlockPos pos, HutType type) {
        return registerHut(colony, pos, type, net.minecraft.util.math.Direction.SOUTH);
    }

    public HutRecord registerHut(ColonyData colony, BlockPos pos, HutType type, net.minecraft.util.math.Direction facing) {
        BlockPos immutable = pos.toImmutable();
        HutRecord record = new HutRecord(immutable, type, 0, null, facing);
        colony.getHuts().put(immutable, record);
        markDirty();
        return record;
    }

    public void unregisterHut(ColonyData colony, BlockPos pos) {
        HutRecord removed = colony.getHuts().remove(pos);
        colony.getBuildQueue().removeIf(order -> order.getHutPos().equals(pos));
        if (removed != null) {
            if (removed.getType() == HutType.TOWN_HALL && pos.equals(colony.getTownHallPos())) {
                // Keep colony alive or let player place a new Town Hall / abandon via /colony abandon
            }
            markDirty();
        }
    }

    public BuildOrder queueBuildOrder(ColonyData colony, BlockPos hutPos, int targetLevel) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null) return null;
        int clampedLevel = Math.max(1, Math.min(hut.getType().getMaxLevel(), targetLevel));
        if (colony.hasQueuedBuildOrderFor(hutPos)) {
            return colony.getBuildOrderFor(hutPos);
        }
        ColonyBlueprint bp = BlueprintGenerator.generate(hut.getType(), clampedLevel, colony.getTheme(), hut.getFacing());
        BuildOrder order = new BuildOrder(hutPos, hut.getType(), clampedLevel, 0, bp.getPlacements().size());
        colony.getBuildQueue().add(order);
        markDirty();
        return order;
    }

    public ColonistEntity recruitColonist(ServerWorld world, ColonyData colony) {
        if (colony.getColonistUuids().size() >= colony.getCitizenCap()) {
            return null;
        }
        ColonistEntity colonist = ModEntities.COLONIST.create(world);
        if (colonist == null) {
            return null;
        }
        HutRecord th = colony.getHut(colony.getTownHallPos());
        BlockPos spawnPos = th != null ? th.getFrontPos(2).up() : colony.getTownHallPos().south(2).up();
        if (!world.getBlockState(spawnPos).isAir()) {
            spawnPos = colony.getTownHallPos().up(1);
        }
        colonist.refreshPositionAndAngles(
                spawnPos.getX() + 0.5,
                spawnPos.getY(),
                spawnPos.getZ() + 0.5,
                world.random.nextFloat() * 360.0f,
                0.0f
        );
        Set<String> usedNames = new HashSet<>();
        for (UUID existingId : colony.getColonistUuids()) {
            Entity existing = world.getEntity(existingId);
            if (existing instanceof ColonistEntity c && c.isAlive()) {
                usedNames.add(c.getColonistName());
            }
        }
        colonist.initializeForColony(colony.getId(), world.random, usedNames);
        world.spawnEntity(colonist);
        colony.getColonistUuids().add(colonist.getUuid());
        ColonyIntegrationApi.fireColonistRecruited(world, colony, colonist);
        assignJobs(world, colony);
        markDirty();
        return colonist;
    }

    public void tick(ServerWorld world) {
        tickCounter++;
        if (tickCounter % 40 != 0) {
            return;
        }
        boolean autoRecruitTick = (tickCounter % 400 == 0);
        for (ColonyData colony : colonies.values()) {
            if (!world.isChunkLoaded(colony.getTownHallPos())) {
                continue;
            }
            pruneDeadColonists(world, colony);
            assignJobs(world, colony);

            if (autoRecruitTick && ColonyConfig.get().autoRecruitCitizens) {
                if (colony.getColonistUuids().size() < colony.getCitizenCap()) {
                    ColonistEntity spawned = recruitColonist(world, colony);
                    if (spawned != null) {
                        notifyOwner(world, colony, Text.translatable(
                                "message.fabriccolonies.colonist_joined",
                                spawned.getColonistName(),
                                colony.getName()
                        ).formatted(Formatting.GREEN));
                    }
                }
            }
        }
    }

    public void pruneDeadColonists(ServerWorld world, ColonyData colony) {
        boolean changed = false;
        Iterator<UUID> it = colony.getColonistUuids().iterator();
        while (it.hasNext()) {
            UUID uuid = it.next();
            Entity entity = world.getEntity(uuid);
            if (entity != null && !entity.isAlive()) {
                it.remove();
                clearWorkerFromHuts(colony, uuid);
                changed = true;
            }
        }
        // Clear workers assigned to huts that no longer exist in colonist set (unless managed externally, e.g. MCA Villager)
        for (HutRecord hut : colony.getHuts().values()) {
            UUID worker = hut.getAssignedWorkerUuid();
            if (worker != null && !colony.getColonistUuids().contains(worker)
                    && !ColonyIntegrationApi.isExternalWorkerValid(world, colony, worker)) {
                hut.setAssignedWorkerUuid(null);
                changed = true;
            }
        }
        if (changed) {
            markDirty();
        }
    }

    /**
     * Recruits a worker specifically for the given hut's profession:
     * 1) First promotes any unemployed citizen already in the colony.
     * 2) Otherwise spawns a new citizen (if under citizenCap) and assigns them immediately.
     * Supports multiple Guards at a Guard Tower, multiple Miners at a Miner's Hut, and multiple Lumberjacks at a Lumberjack's Hut!
     */
    public ColonistEntity recruitOrPromoteForHut(ServerWorld world, ColonyData colony, BlockPos hutPos) {
        HutRecord hut = colony.getHut(hutPos);
        if (hut == null || !hut.getType().needsWorker()) return null;

        // 1) Look for an unemployed citizen first
        for (UUID uuid : colony.getColonistUuids()) {
            Entity e = world.getEntity(uuid);
            if (e instanceof ColonistEntity c && c.isAlive() && c.getJob() == ColonistJob.UNEMPLOYED) {
                assignColonistToHut(colony, hut, c);
                markDirty();
                return c;
            }
        }

        // 2) Otherwise spawn a new citizen if cap allows
        ColonistEntity spawned = recruitColonist(world, colony);
        if (spawned != null) {
            assignColonistToHut(colony, hut, spawned);
            markDirty();
            return spawned;
        }
        return null;
    }

    private static void assignColonistToHut(ColonyData colony, HutRecord hut, ColonistEntity worker) {
        if (hut.getAssignedWorkerUuid() == null) {
            hut.setAssignedWorkerUuid(worker.getUuid());
        }
        worker.setJob(hut.getType().getJob(), hut.getPos());
        // Guards default to Patrol (protectTargetUuid = null)
        worker.setProtectTargetUuid(null);
    }

    /**
     * Reassigns ANY living colonist to a different profession (including UNEMPLOYED)
     * directly from the Town Hall Citizen Control Center.
     */
    public boolean changeColonistJob(ServerWorld world, ColonyData colony, ColonistEntity colonist, ColonistJob newJob) {
        if (colony == null || colonist == null || !colonist.isAlive() || newJob == null) return false;
        // Clear from any previous primary hut slot & clear old duties/requests
        clearWorkerFromHuts(colony, colonist.getUuid());
        colonist.setProtectTargetUuid(null);
        colonist.setAssignedZoneId(0);
        colonist.setWorkWithoutGuard(false);
        colonist.setTarget(null);
        colony.resolveAllRequestsFor(colonist.getUuid());

        if (newJob == ColonistJob.UNEMPLOYED) {
            colonist.setJob(ColonistJob.UNEMPLOYED, null);
            colonist.setActivityKey("status.fabriccolonies.idle");
            markDirty();
            return true;
        }

        // Prefer a matching hut with no primary worker; otherwise share any matching hut of that profession
        HutRecord targetHut = null;
        for (HutRecord hut : colony.getHuts().values()) {
            if (hut.getType().needsWorker() && hut.getType().getJob() == newJob) {
                if (hut.getAssignedWorkerUuid() == null) {
                    targetHut = hut;
                    break;
                }
                if (targetHut == null) {
                    targetHut = hut;
                }
            }
        }
        if (targetHut == null) {
            return false;
        }

        if (targetHut.getAssignedWorkerUuid() == null) {
            targetHut.setAssignedWorkerUuid(colonist.getUuid());
        }
        colonist.setJob(newJob, targetHut.getPos());
        colonist.setActivityKey("status.fabriccolonies.idle");
        markDirty();
        return true;
    }

    public void assignJobs(ServerWorld world, ColonyData colony) {
        // Collect loaded unemployed colonists (preserve ANY worker bound to a valid matching hut!)
        List<ColonistEntity> unemployed = new ArrayList<>();
        for (UUID uuid : colony.getColonistUuids()) {
            Entity entity = world.getEntity(uuid);
            if (entity instanceof ColonistEntity colonist && colonist.isAlive()) {
                HutRecord existing = colony.findHutForWorker(uuid);
                if (existing != null) {
                    if (colonist.getJob() != existing.getType().getJob() || !existing.getPos().equals(colonist.getWorkHutPos())) {
                        colonist.setJob(existing.getType().getJob(), existing.getPos());
                    }
                    continue;
                }
                // Preserve extra recruited or manually job-changed colonists bound to any valid matching hut!
                BlockPos wHutPos = colonist.getWorkHutPos();
                HutRecord wHut = wHutPos != null ? colony.getHut(wHutPos) : null;
                if (wHut != null && colonist.getJob() != ColonistJob.UNEMPLOYED
                        && wHut.getType().getJob() == colonist.getJob()) {
                    continue;
                }
                if (colonist.getJob() != ColonistJob.UNEMPLOYED) {
                    colonist.setJob(ColonistJob.UNEMPLOYED, null);
                }
                unemployed.add(colonist);
            }
        }

        if (unemployed.isEmpty()) {
            return;
        }

        // Prioritize Builder first, then Guard, Farmer, Lumberjack, Miner, Courier
        List<HutRecord> hutsNeedingWorkers = new ArrayList<>();
        for (HutRecord hut : colony.getHuts().values()) {
            if (hut.getType().needsWorker() && hut.getAssignedWorkerUuid() == null) {
                hutsNeedingWorkers.add(hut);
            }
        }
        hutsNeedingWorkers.sort(Comparator.comparingInt(h -> getJobPriority(h.getType())));

        int idx = 0;
        for (HutRecord hut : hutsNeedingWorkers) {
            if (idx >= unemployed.size()) break;
            ColonistEntity worker = unemployed.get(idx++);
            hut.setAssignedWorkerUuid(worker.getUuid());
            worker.setJob(hut.getType().getJob(), hut.getPos());
            markDirty();
        }
    }

    private static int getJobPriority(HutType type) {
        return switch (type) {
            case BUILDER -> 0;
            case GUARD_TOWER -> 1;
            case FARMER -> 2;
            case LUMBERJACK -> 3;
            case MINER -> 4;
            case COOK -> 5;
            case FISHERMAN -> 6;
            case HERDER -> 7;
            case BLACKSMITH -> 8;
            case WAREHOUSE -> 9;
            default -> 15;
        };
    }

    private void clearWorkerFromHuts(ColonyData colony, UUID workerUuid) {
        for (HutRecord hut : colony.getHuts().values()) {
            if (workerUuid.equals(hut.getAssignedWorkerUuid())) {
                hut.setAssignedWorkerUuid(null);
            }
        }
    }

    public static void notifyOwner(ServerWorld world, ColonyData colony, Text message) {
        ServerPlayerEntity owner = world.getServer().getPlayerManager().getPlayer(colony.getOwnerUuid());
        if (owner != null) {
            owner.sendMessage(message, false);
        }
    }

    @Override
    public NbtCompound writeNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        nbt.putInt("NextColonyId", nextColonyId);
        NbtList list = new NbtList();
        for (ColonyData colony : colonies.values()) {
            list.add(colony.toNbt());
        }
        nbt.put("Colonies", list);
        return nbt;
    }

    public static ColonyManager fromNbt(NbtCompound nbt, RegistryWrapper.WrapperLookup registryLookup) {
        ColonyManager manager = new ColonyManager();
        manager.nextColonyId = Math.max(1, nbt.getInt("NextColonyId"));
        NbtList list = nbt.getList("Colonies", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < list.size(); i++) {
            ColonyData colony = ColonyData.fromNbt(list.getCompound(i));
            manager.colonies.put(colony.getId(), colony);
        }
        return manager;
    }
}
