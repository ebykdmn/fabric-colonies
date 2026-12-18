package com.fabriccolonies.colony;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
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
        this.pos = pos.toImmutable();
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
        this.workAreaPos = workAreaPos != null ? workAreaPos.toImmutable() : null;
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
        return pos.offset(facing, distance);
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

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putLong("Pos", pos.asLong());
        nbt.putString("Type", type.getBlockId());
        nbt.putInt("Level", level);
        nbt.putString("Facing", facing.getName());
        if (assignedWorkerUuid != null) {
            nbt.putUuid("Worker", assignedWorkerUuid);
        }
        if (workAreaPos != null) {
            nbt.putLong("WorkAreaPos", workAreaPos.asLong());
        }
        nbt.putInt("WorkAreaRadius", getWorkAreaRadius());
        nbt.putBoolean("EscortMiner", escortMiner);
        return nbt;
    }

    public static HutRecord fromNbt(NbtCompound nbt) {
        BlockPos pos = BlockPos.fromLong(nbt.getLong("Pos"));
        HutType type = HutType.byId(nbt.getString("Type"));
        int level = nbt.getInt("Level");
        UUID worker = nbt.containsUuid("Worker") ? nbt.getUuid("Worker") : null;
        Direction facing = Direction.SOUTH;
        if (nbt.contains("Facing")) {
            Direction parsed = Direction.byName(nbt.getString("Facing"));
            if (parsed != null && parsed.getAxis().isHorizontal()) {
                facing = parsed;
            }
        }
        HutRecord record = new HutRecord(pos, type, level, worker, facing);
        if (nbt.contains("WorkAreaPos")) {
            record.setWorkAreaPos(BlockPos.fromLong(nbt.getLong("WorkAreaPos")));
        }
        if (nbt.contains("WorkAreaRadius")) {
            record.setWorkAreaRadius(nbt.getInt("WorkAreaRadius"));
        }
        record.setEscortMiner(nbt.getBoolean("EscortMiner"));
        return record;
    }
}
