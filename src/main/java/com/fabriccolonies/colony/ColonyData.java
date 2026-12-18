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
    private ColonyTheme theme = ColonyTheme.OAK;
    private final Map<BlockPos, HutRecord> huts = new LinkedHashMap<>();
    private final List<BuildOrder> buildQueue = new ArrayList<>();
    private final Set<UUID> colonistUuids = new LinkedHashSet<>();
    private final List<WorkZone> workZones = new ArrayList<>();
    private final List<ColonyRequest> requests = new ArrayList<>();
    private final List<DeathRecord> deathRecords = new ArrayList<>();
    private final Set<BlockPos> postboxPositions = new LinkedHashSet<>();
    private int nextZoneId = 1;
    private int nextRequestId = 1;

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

    public ColonyTheme getTheme() {
        return theme;
    }

    public void setTheme(ColonyTheme theme) {
        this.theme = theme != null ? theme : ColonyTheme.OAK;
    }

    public boolean hasActiveHut(HutType type) {
        for (HutRecord hut : huts.values()) {
            if (hut.getType() == type && hut.getAssignedWorkerUuid() != null) {
                return true;
            }
        }
        return false;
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

    // ==================== NUMBERED WORK ZONES (Mine #1, #2 / Lumber #1, #2) ====================
    public List<WorkZone> getWorkZones() {
        return workZones;
    }

    public List<WorkZone> getWorkZonesByKind(String kind) {
        List<WorkZone> result = new ArrayList<>();
        for (WorkZone z : workZones) {
            if (z.getKind().equalsIgnoreCase(kind)) result.add(z);
        }
        return result;
    }

    public WorkZone getWorkZoneById(int zoneId) {
        for (WorkZone z : workZones) {
            if (z.getId() == zoneId) return z;
        }
        return null;
    }

    public WorkZone addWorkZone(String kind, BlockPos center, int radius) {
        int id = nextZoneId++;
        // Find smallest unused 1-based number for this specific zone kind (Mine #1, Lumber #1, Pond #1, Pasture #1...)
        Set<Integer> usedNums = new HashSet<>();
        for (WorkZone existing : workZones) {
            if (existing.getKind().equalsIgnoreCase(kind)) {
                usedNums.add(existing.getDisplayNumber());
            }
        }
        int displayNum = 1;
        while (usedNums.contains(displayNum)) {
            displayNum++;
        }
        WorkZone zone = new WorkZone(id, displayNum, kind, center, radius);
        workZones.add(zone);
        return zone;
    }

    public boolean removeWorkZone(int zoneId) {
        return workZones.removeIf(z -> z.getId() == zoneId);
    }

    /** Checks whether a work zone square centered at centerPos with radius overlaps any building's roof footprint. */
    public HutRecord findOverlappingHutForZone(BlockPos centerPos, int zoneRadius) {
        for (HutRecord existing : huts.values()) {
            int existingRoofHalf = existing.getType().getFootprintSize() / 2 + 1;
            int minDist = zoneRadius + existingRoofHalf + 1;
            int dx = Math.abs(centerPos.getX() - existing.getPos().getX());
            int dz = Math.abs(centerPos.getZ() - existing.getPos().getZ());
            if (dx <= minDist && dz <= minDist) {
                return existing;
            }
        }
        return null;
    }

    // ==================== TOWN HALL REQUEST BOARD ====================
    public List<ColonyRequest> getRequests() {
        return requests;
    }

    public int countOpenRequests() {
        int count = 0;
        for (ColonyRequest req : requests) {
            if (!req.isResolved()) count++;
        }
        return count;
    }

    /**
     * Opens a request if this colonist does not already have an open request for the same key.
     * Returns true ONLY when a brand-new request was created (so chat is notified ONCE, never spammed!).
     */
    public boolean openRequest(UUID colonistUuid, String colonistName, String jobId, String requestKey) {
        return openRequest(colonistUuid, colonistName, jobId, requestKey, "");
    }

    public boolean openRequest(UUID colonistUuid, String colonistName, String jobId, String requestKey, String detail) {
        for (ColonyRequest r : requests) {
            if (!r.isResolved() && colonistUuid.equals(r.getColonistUuid()) && requestKey.equals(r.getRequestKey())) {
                if (detail != null && !detail.isEmpty()) r.setDetail(detail);
                return false; // Already open -> do NOT spam chat!
            }
        }
        ColonyRequest created = new ColonyRequest(nextRequestId++, colonistUuid, colonistName, jobId, requestKey, detail, false);
        requests.add(0, created);
        trimResolvedRequests();
        return true;
    }

    /** Marks a matching open request as resolved (crossed out in Town Hall UI). */
    public boolean resolveRequest(UUID colonistUuid, String requestKey) {
        boolean changed = false;
        for (ColonyRequest r : requests) {
            if (!r.isResolved() && colonistUuid.equals(r.getColonistUuid()) && requestKey.equals(r.getRequestKey())) {
                r.setResolved(true);
                changed = true;
            }
        }
        if (changed) trimResolvedRequests();
        return changed;
    }

    public void resolveAllRequestsFor(UUID colonistUuid) {
        for (ColonyRequest r : requests) {
            if (!r.isResolved() && colonistUuid.equals(r.getColonistUuid())) {
                r.setResolved(true);
            }
        }
        trimResolvedRequests();
    }

    public void clearResolvedRequests() {
        requests.removeIf(ColonyRequest::isResolved);
    }

    // ==================== DEATH LOG / CASUALTY STATISTICS ====================
    public List<DeathRecord> getDeathRecords() {
        return deathRecords;
    }

    public void addDeathRecord(DeathRecord record) {
        if (record == null) return;
        deathRecords.add(0, record);
        while (deathRecords.size() > 50) {
            deathRecords.remove(deathRecords.size() - 1);
        }
    }

    public void clearDeathRecords() {
        deathRecords.clear();
    }

    // ==================== COLONY POSTBOXES (54-SLOT CARGO CHESTS) ====================
    public Set<BlockPos> getPostboxPositions() {
        return postboxPositions;
    }

    public void registerPostbox(BlockPos pos) {
        if (pos != null) postboxPositions.add(pos.toImmutable());
    }

    public void unregisterPostbox(BlockPos pos) {
        if (pos != null) postboxPositions.remove(pos);
    }

    private void trimResolvedRequests() {
        int resolvedSeen = 0;
        Iterator<ColonyRequest> it = requests.iterator();
        while (it.hasNext()) {
            if (it.next().isResolved()) {
                resolvedSeen++;
                if (resolvedSeen > 12) it.remove();
            }
        }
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

    /**
     * Checks whether placing a hut of newType at candidatePos would overlap or touch
     * the roof overhang of any existing hut (enforces at least 1 empty block gap between roofs).
     * For 5x5 huts (roof overhang = 3 each), requires dx >= 8 or dz >= 8.
     */
    public HutRecord findOverlappingHut(BlockPos candidatePos, HutType newType) {
        int newRoofHalf = newType.getFootprintSize() / 2 + 1;
        for (HutRecord existing : huts.values()) {
            if (existing.getPos().equals(candidatePos)) continue;
            int existingRoofHalf = existing.getType().getFootprintSize() / 2 + 1;
            int minClearGap = newRoofHalf + existingRoofHalf + 1; // +1 guarantees 1 empty air block between roof eaves
            int dx = Math.abs(candidatePos.getX() - existing.getPos().getX());
            int dz = Math.abs(candidatePos.getZ() - existing.getPos().getZ());
            if (dx <= minClearGap && dz <= minClearGap) {
                return existing;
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
        nbt.putString("Theme", theme.getId());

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

        nbt.putInt("NextZoneId", nextZoneId);
        NbtList zoneList = new NbtList();
        for (WorkZone zone : workZones) {
            zoneList.add(zone.toNbt());
        }
        nbt.put("WorkZones", zoneList);

        nbt.putInt("NextRequestId", nextRequestId);
        NbtList reqList = new NbtList();
        for (ColonyRequest req : requests) {
            reqList.add(req.toNbt());
        }
        nbt.put("Requests", reqList);

        NbtList deathList = new NbtList();
        for (DeathRecord dr : deathRecords) {
            deathList.add(dr.toNbt());
        }
        nbt.put("DeathRecords", deathList);

        NbtList postboxList = new NbtList();
        for (BlockPos pb : postboxPositions) {
            NbtCompound p = new NbtCompound();
            p.putLong("Pos", pb.asLong());
            postboxList.add(p);
        }
        nbt.put("Postboxes", postboxList);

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
        if (nbt.contains("Theme")) {
            colony.theme = ColonyTheme.byId(nbt.getString("Theme"));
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

        if (nbt.contains("NextZoneId")) {
            colony.nextZoneId = Math.max(1, nbt.getInt("NextZoneId"));
        }
        NbtList zoneList = nbt.getList("WorkZones", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < zoneList.size(); i++) {
            WorkZone z = WorkZone.fromNbt(zoneList.getCompound(i));
            colony.workZones.add(z);
            colony.nextZoneId = Math.max(colony.nextZoneId, z.getId() + 1);
        }

        if (nbt.contains("NextRequestId")) {
            colony.nextRequestId = Math.max(1, nbt.getInt("NextRequestId"));
        }
        NbtList reqList = nbt.getList("Requests", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < reqList.size(); i++) {
            ColonyRequest r = ColonyRequest.fromNbt(reqList.getCompound(i));
            colony.requests.add(r);
            colony.nextRequestId = Math.max(colony.nextRequestId, r.getId() + 1);
        }

        NbtList deathList = nbt.getList("DeathRecords", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < deathList.size(); i++) {
            colony.deathRecords.add(DeathRecord.fromNbt(deathList.getCompound(i)));
        }

        NbtList postboxList = nbt.getList("Postboxes", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < postboxList.size(); i++) {
            colony.postboxPositions.add(BlockPos.fromLong(postboxList.getCompound(i).getLong("Pos")));
        }

        return colony;
    }
}
