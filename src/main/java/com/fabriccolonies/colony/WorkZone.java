package com.fabriccolonies.colony;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Persistent numbered work zone (Mine #1, Lumber #1, Pond #1, Pasture #1...).
 * `id` is globally unique; `displayNumber` is 1-based per zone kind so the first Lumber zone is ALWAYS #1!
 * Pasture zones also store configurable per-species adult keep counts (Cows, Sheep, Pigs, Chickens).
 */
public class WorkZone {
    public static final String KIND_MINE = "MINE";
    public static final String KIND_LUMBER = "LUMBER";
    public static final String KIND_POND = "POND";
    public static final String KIND_PASTURE = "PASTURE";

    /** Reliable Mine excavation modes (with live 3D white wireframe preview on Mine Marker!) */
    public static final int MINE_MODE_TUNNEL = 0; // 3x3 horizontal tunnel (into wall) OR vertical 3x3 shaft (into ground)
    public static final int MINE_MODE_ROOM = 1;   // 8x8x3 clean chamber centered at marker
    public static final int MINE_MODE_FLAT = 2;   // 11x11 flatten hills down to center Y
    public static final int MINE_MODE_STAIRS = 3; // 3-wide x 4-high straight downward staircase along facing!
    public static final int MINE_MODE_QUARRY = 4; // 9x9 stepped open-top quarry down by mineDepth (4..16)
    public static final int MINE_MODE_COUNT = 5;

    private final int id;
    private final int displayNumber;
    private final String kind;
    private final BlockPos center;
    private final int radius;

    private int mineMode = MINE_MODE_TUNNEL;
    private int mineDepth = 16;
    private boolean mineVertical = false;
    private Direction facing = Direction.NORTH;

    // Configurable Pasture adult keep counts (breed up to keep+1, cull 1 adult whenever adults > keep!)
    private int keepCows = 2;
    private int keepSheep = 2;
    private int keepPigs = 2;
    private int keepChickens = 2;

    public WorkZone(int id, String kind, BlockPos center, int radius) {
        this(id, id, kind, center, radius);
    }

    public WorkZone(int id, int displayNumber, String kind, BlockPos center, int radius) {
        this.id = id;
        this.displayNumber = Math.max(1, displayNumber);
        if (KIND_LUMBER.equalsIgnoreCase(kind)) {
            this.kind = KIND_LUMBER;
        } else if (KIND_POND.equalsIgnoreCase(kind)) {
            this.kind = KIND_POND;
        } else if (KIND_PASTURE.equalsIgnoreCase(kind)) {
            this.kind = KIND_PASTURE;
        } else {
            this.kind = KIND_MINE;
        }
        this.center = center.toImmutable();
        this.radius = Math.max(2, Math.min(12, radius));
    }

    public int getId() { return id; }
    public int getDisplayNumber() { return displayNumber; }
    public String getKind() { return kind; }
    public BlockPos getCenter() { return center; }
    public int getRadius() { return radius; }
    public boolean isMine() { return KIND_MINE.equals(kind); }
    public boolean isLumber() { return KIND_LUMBER.equals(kind); }
    public boolean isPond() { return KIND_POND.equals(kind); }
    public boolean isPasture() { return KIND_PASTURE.equals(kind); }

    public int getMineMode() { return mineMode; }
    public void setMineMode(int mode) { this.mineMode = Math.floorMod(mode, MINE_MODE_COUNT); }
    public void cycleMineMode() { this.mineMode = (this.mineMode + 1) % MINE_MODE_COUNT; }

    public int getMineDepth() { return mineDepth; }
    public void setMineDepth(int depth) { this.mineDepth = Math.max(4, Math.min(120, depth)); }
    public void adjustMineDepth(int delta) {
        int maxD = (mineMode == MINE_MODE_STAIRS) ? 120 : (mineMode == MINE_MODE_QUARRY ? 16 : 32);
        int minD = (mineMode == MINE_MODE_STAIRS) ? 8 : 4;
        this.mineDepth = Math.max(minD, Math.min(maxD, this.mineDepth + delta));
    }

    public boolean isMineVertical() { return mineVertical; }
    public void setMineVertical(boolean vertical) { this.mineVertical = vertical; }

    public Direction getFacing() { return facing; }
    public void setFacing(Direction dir) {
        if (dir != null && dir.getAxis().isHorizontal()) this.facing = dir;
    }

    public int getKeepCows() { return keepCows; }
    public void setKeepCows(int v) { this.keepCows = Math.max(0, Math.min(30, v)); }

    public int getKeepSheep() { return keepSheep; }
    public void setKeepSheep(int v) { this.keepSheep = Math.max(0, Math.min(30, v)); }

    public int getKeepPigs() { return keepPigs; }
    public void setKeepPigs(int v) { this.keepPigs = Math.max(0, Math.min(30, v)); }

    public int getKeepChickens() { return keepChickens; }
    public void setKeepChickens(int v) { this.keepChickens = Math.max(0, Math.min(30, v)); }

    public int getKeepForSpecies(int speciesIdx) {
        return switch (speciesIdx) {
            case 0 -> keepCows;
            case 1 -> keepSheep;
            case 2 -> keepPigs;
            case 3 -> keepChickens;
            default -> 2;
        };
    }

    public void adjustKeepForSpecies(int speciesIdx, int delta) {
        switch (speciesIdx) {
            case 0 -> setKeepCows(keepCows + delta);
            case 1 -> setKeepSheep(keepSheep + delta);
            case 2 -> setKeepPigs(keepPigs + delta);
            case 3 -> setKeepChickens(keepChickens + delta);
            default -> {}
        }
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putInt("Id", id);
        nbt.putInt("DisplayNumber", displayNumber);
        nbt.putString("Kind", kind);
        nbt.putLong("Center", center.asLong());
        nbt.putInt("Radius", radius);
        if (isMine()) {
            nbt.putInt("MineMode", mineMode);
            nbt.putInt("MineDepth", mineDepth);
            nbt.putBoolean("MineVertical", mineVertical);
            nbt.putString("Facing", facing.getName());
        }
        if (isPasture()) {
            nbt.putInt("KeepCows", keepCows);
            nbt.putInt("KeepSheep", keepSheep);
            nbt.putInt("KeepPigs", keepPigs);
            nbt.putInt("KeepChickens", keepChickens);
        }
        return nbt;
    }

    public static WorkZone fromNbt(NbtCompound nbt) {
        int id = nbt.getInt("Id");
        int displayNum = nbt.contains("DisplayNumber") ? nbt.getInt("DisplayNumber") : id;
        WorkZone z = new WorkZone(
                id,
                displayNum,
                nbt.getString("Kind"),
                BlockPos.fromLong(nbt.getLong("Center")),
                nbt.getInt("Radius")
        );
        if (nbt.contains("MineMode")) z.setMineMode(nbt.getInt("MineMode"));
        if (nbt.contains("MineDepth")) z.setMineDepth(nbt.getInt("MineDepth"));
        if (nbt.contains("MineVertical")) z.setMineVertical(nbt.getBoolean("MineVertical"));
        if (nbt.contains("Facing")) {
            Direction d = Direction.byName(nbt.getString("Facing"));
            if (d != null) z.setFacing(d);
        }
        if (nbt.contains("KeepCows")) z.setKeepCows(nbt.getInt("KeepCows"));
        if (nbt.contains("KeepSheep")) z.setKeepSheep(nbt.getInt("KeepSheep"));
        if (nbt.contains("KeepPigs")) z.setKeepPigs(nbt.getInt("KeepPigs"));
        if (nbt.contains("KeepChickens")) z.setKeepChickens(nbt.getInt("KeepChickens"));
        return z;
    }
}
