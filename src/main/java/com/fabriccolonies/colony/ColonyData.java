package com.fabriccolonies.colony;

import com.fabriccolonies.config.ColonyConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.util.math.BlockPos;

import java.util.*;

public class ColonyData {
    private final int id;
    private String name;
    private final UUID ownerUuid;
    private String ownerName;
    private BlockPos townHallPos;
    private boolean freeBuildMode;
    private final Map<BlockPos, HutRecord> huts = new LinkedHashMap<>();
    private final List<BuildOrder> buildQueue = new ArrayList<>();
    private final Set<UUID> colonistUuids = new LinkedHashSet<>();

    public ColonyData(int id, String name, UUID ownerUuid, String ownerName, BlockPos townHallPos) {
        this.id = id;
        this.name = name;
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.townHallPos = townHallPos.toImmutable();
        this.freeBuildMode = !ColonyConfig.get().requireBuildingMaterials;
    }

    public int getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.isBlank()) {
            this.name = name.trim();
        }
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public BlockPos getTownHallPos() {
        return townHallPos;
    }

    public void setTownHallPos(BlockPos townHallPos) {
        this.townHallPos = townHallPos.toImmutable();
    }

    public boolean isFreeBuildMode() {
        return freeBuildMode;
    }

    public void setFreeBuildMode(boolean freeBuildMode) {
        this.freeBuildMode = freeBuildMode;
    }

    public Map<BlockPos, HutRecord> getHuts() {
        return huts;
    }

    public HutRecord getHut(BlockPos pos) {
        return huts.get(pos);
    }

    public List<BuildOrder> getBuildQueue() {
        return buildQueue;
    }

    public Set<UUID> getColonistUuids() {
        return colonistUuids;
    }

    public int getTownHallLevel() {
        HutRecord th = huts.get(townHallPos);
        return th != null ? Math.max(1, th.getLevel()) : 1;
    }

    public int getRadius() {
        ColonyConfig cfg = ColonyConfig.get();
        return cfg.baseColonyRadius + (getTownHallLevel() - 1) * cfg.radiusPerTownHallLevel;
    }

    public boolean contains(BlockPos pos) {
        double dx = pos.getX() - townHallPos.getX();
        double dz = pos.getZ() - townHallPos.getZ();
        int r = getRadius();
        return (dx * dx + dz * dz) <= (double) r * r;
    }

    public int getCitizenCap() {
        ColonyConfig cfg = ColonyConfig.get();
        int cap = cfg.baseCitizenCap + (getTownHallLevel() - 1) * 2;
        for (HutRecord hut : huts.values()) {
            if (hut.getType() == HutType.CITIZEN_HOUSE) {
                cap += Math.max(1, hut.getLevel()) * cfg.citizensPerHouseLevel;
            }
        }
        return Math.min(cfg.maxColonyCitizens, cap);
    }

    public boolean hasQueuedBuildOrderFor(BlockPos hutPos) {
        for (BuildOrder order : buildQueue) {
            if (order.getHutPos().equals(hutPos)) {
                return true;
            }
        }
        return false;
    }

    public BuildOrder getBuildOrderFor(BlockPos hutPos) {
        for (BuildOrder order : buildQueue) {
            if (order.getHutPos().equals(hutPos)) {
                return order;
            }
        }
        return null;
    }

    public List<HutRecord> getHutsByType(HutType type) {
        List<HutRecord> result = new ArrayList<>();
        for (HutRecord hut : huts.values()) {
            if (hut.getType() == type) {
                result.add(hut);
            }
        }
        return result;
    }

    public HutRecord findHutForWorker(UUID workerUuid) {
        if (workerUuid == null) return null;
        for (HutRecord hut : huts.values()) {
            if (workerUuid.equals(hut.getAssignedWorkerUuid())) {
                return hut;
            }
        }
        return null;
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putInt("Id", id);
        nbt.putString("Name", name);
        nbt.putUuid("OwnerUuid", ownerUuid);
        nbt.putString("OwnerName", ownerName);
        nbt.putLong("TownHallPos", townHallPos.asLong());
        nbt.putBoolean("FreeBuildMode", freeBuildMode);

        NbtList hutList = new NbtList();
        for (HutRecord hut : huts.values()) {
            hutList.add(hut.toNbt());
        }
        nbt.put("Huts", hutList);

        NbtList orderList = new NbtList();
        for (BuildOrder order : buildQueue) {
            orderList.add(order.toNbt());
        }
        nbt.put("BuildQueue", orderList);

        NbtList colonistList = new NbtList();
        for (UUID uuid : colonistUuids) {
            NbtCompound c = new NbtCompound();
            c.putUuid("Id", uuid);
            colonistList.add(c);
        }
        nbt.put("Colonists", colonistList);

        return nbt;
    }

    public static ColonyData fromNbt(NbtCompound nbt) {
        ColonyData colony = new ColonyData(
                nbt.getInt("Id"),
                nbt.getString("Name"),
                nbt.getUuid("OwnerUuid"),
                nbt.getString("OwnerName"),
                BlockPos.fromLong(nbt.getLong("TownHallPos"))
        );
        if (nbt.contains("FreeBuildMode")) {
            colony.freeBuildMode = nbt.getBoolean("FreeBuildMode");
        }

        NbtList hutList = nbt.getList("Huts", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < hutList.size(); i++) {
            HutRecord hut = HutRecord.fromNbt(hutList.getCompound(i));
            colony.huts.put(hut.getPos(), hut);
        }

        NbtList orderList = nbt.getList("BuildQueue", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < orderList.size(); i++) {
            colony.buildQueue.add(BuildOrder.fromNbt(orderList.getCompound(i)));
        }

        NbtList colonistList = nbt.getList("Colonists", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < colonistList.size(); i++) {
            NbtCompound c = colonistList.getCompound(i);
            if (c.containsUuid("Id")) {
                colony.colonistUuids.add(c.getUuid("Id"));
            }
        }

        return colony;
    }
}
