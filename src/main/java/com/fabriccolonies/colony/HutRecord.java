package com.fabriccolonies.colony;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class HutRecord {
    private final BlockPos pos;
    private final HutType type;
    private int level;
    private UUID assignedWorkerUuid;
    private Direction facing;
    @Nullable
    private BlockPos workAreaPos;
    private int workAreaRadius;
    private boolean escortMiner;

    public HutRecord(BlockPos pos, HutType type, int level, UUID assignedWorkerUuid) {
        this(pos, type, level, assignedWorkerUuid, Direction.SOUTH);
    }

    public HutRecord(BlockPos pos, HutType type, int level, UUID assignedWorkerUuid, Direction facing) {
        this.pos = pos.immutable();
        this.type = type;
        this.level = Math.max(0, Math.min(type.getMaxLevel(), level));
        this.assignedWorkerUuid = assignedWorkerUuid;
        this.facing = (facing != null && facing.getAxis().isHorizontal()) ? facing : Direction.SOUTH;
        this.workAreaRadius = (type == HutType.LUMBERJACK) ? 7 : 4;
        this.escortMiner = false;
    }

    public BlockPos getPos() {
        return pos;
    }

    public HutType getType() {
        return type;
    }

    public int getLevel() {
        return level;
    }

    public void setLevel(int level) {
        this.level = Math.max(0, Math.min(type.getMaxLevel(), level));
    }

    public UUID getAssignedWorkerUuid() {
        return assignedWorkerUuid;
    }

    public void setAssignedWorkerUuid(UUID assignedWorkerUuid) {
        this.assignedWorkerUuid = assignedWorkerUuid;
    }

    public Direction getFacing() {
        return facing;
    }

    public void setFacing(Direction facing) {
        if (facing != null && facing.getAxis().isHorizontal()) {
            this.facing = facing;
        }
    }

    @Nullable
    public BlockPos getWorkAreaPos() {
        return workAreaPos;
    }

    public void setWorkAreaPos(@Nullable BlockPos workAreaPos) {
        this.workAreaPos = workAreaPos != null ? workAreaPos.immutable() : null;
    }

    public int getWorkAreaRadius() {
        return workAreaRadius > 0 ? workAreaRadius : (type == HutType.LUMBERJACK ? 7 : 4);
    }

    public void setWorkAreaRadius(int radius) {
        this.workAreaRadius = Math.max(3, Math.min(12, radius));
    }

    public boolean isEscortMiner() {
        return escortMiner;
    }

    public void setEscortMiner(boolean escortMiner) {
        this.escortMiner = escortMiner;
    }

    /** Returns a position directly outside the front door of this hut. */
    public BlockPos getFrontPos(int distance) {
        return pos.relative(facing, distance);
    }

    /** Generates clockwise perimeter offsets (dx, dz) around a square of radius r (e.g., r=4 -> 32 steps). */
    public static java.util.List<int[]> buildSquarePerimeter(int r) {
        java.util.List<int[]> pts = new java.util.ArrayList<>(r * 8);
        for (int x = -r; x < r; x++) pts.add(new int[]{x, -r});
        for (int z = -r; z < r; z++) pts.add(new int[]{r, z});
        for (int x = r; x > -r; x--) pts.add(new int[]{x, r});
        for (int z = r; z > -r; z--) pts.add(new int[]{-r, z});
        return pts;
    }

    public boolean canUpgrade() {
        return level < type.getMaxLevel();
    }

    public static UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putLong("Pos", pos.asLong());
        nbt.putString("Type", type.getBlockId());
        nbt.putInt("Level", level);
        nbt.putString("Facing", facing.getName());
        if (assignedWorkerUuid != null) {
            nbt.putString("Worker", assignedWorkerUuid.toString());
        }
        if (workAreaPos != null) {
            nbt.putLong("WorkAreaPos", workAreaPos.asLong());
        }
        nbt.putInt("WorkAreaRadius", getWorkAreaRadius());
        nbt.putBoolean("EscortMiner", escortMiner);
        return nbt;
    }

    public static HutRecord fromNbt(CompoundTag nbt) {
        BlockPos pos = BlockPos.of(nbt.getLongOr("Pos", 0L));
        HutType type = HutType.byId(nbt.getStringOr("Type", "town_hall_hut"));
        int level = nbt.getIntOr("Level", 0);
        UUID worker = parseUuidSafe(nbt.getStringOr("Worker", ""));
        Direction facing = Direction.SOUTH;
        String fStr = nbt.getStringOr("Facing", "");
        if (!fStr.isEmpty()) {
            Direction parsed = Direction.byName(fStr);
            if (parsed != null && parsed.getAxis().isHorizontal()) {
                facing = parsed;
            }
        }
        HutRecord record = new HutRecord(pos, type, level, worker, facing);
        long workAreaPacked = nbt.getLongOr("WorkAreaPos", Long.MIN_VALUE);
        if (workAreaPacked != Long.MIN_VALUE) {
            record.setWorkAreaPos(BlockPos.of(workAreaPacked));
        }
        int r = nbt.getIntOr("WorkAreaRadius", 0);
        if (r > 0) {
            record.setWorkAreaRadius(r);
        }
        record.setEscortMiner(nbt.getBooleanOr("EscortMiner", false));
        return record;
    }
}
