package com.fabriccolonies.colony;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

import java.util.UUID;

public class HutRecord {
    private final BlockPos pos;
    private final HutType type;
    private int level;
    private UUID assignedWorkerUuid;

    public HutRecord(BlockPos pos, HutType type, int level, UUID assignedWorkerUuid) {
        this.pos = pos.toImmutable();
        this.type = type;
        this.level = Math.max(0, Math.min(type.getMaxLevel(), level));
        this.assignedWorkerUuid = assignedWorkerUuid;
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

    public boolean canUpgrade() {
        return level < type.getMaxLevel();
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putLong("Pos", pos.asLong());
        nbt.putString("Type", type.getBlockId());
        nbt.putInt("Level", level);
        if (assignedWorkerUuid != null) {
            nbt.putUuid("Worker", assignedWorkerUuid);
        }
        return nbt;
    }

    public static HutRecord fromNbt(NbtCompound nbt) {
        BlockPos pos = BlockPos.fromLong(nbt.getLong("Pos"));
        HutType type = HutType.byId(nbt.getString("Type"));
        int level = nbt.getInt("Level");
        UUID worker = nbt.containsUuid("Worker") ? nbt.getUuid("Worker") : null;
        return new HutRecord(pos, type, level, worker);
    }
}
