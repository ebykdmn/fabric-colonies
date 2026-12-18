package com.fabriccolonies.colony;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;

/**
 * Persistent record of a colonist's death (who, job, level, cause, coordinates, world day)
 * displayed in the Town Hall Statistics / Casualty Log screen.
 */
public class DeathRecord {
    private final String colonistName;
    private final String jobId;
    private final int skillLevel;
    private final BlockPos deathPos;
    private final String cause;
    private final long worldDay;

    public DeathRecord(String colonistName, String jobId, int skillLevel, BlockPos deathPos, String cause, long worldDay) {
        this.colonistName = colonistName != null ? colonistName : "Colonist";
        this.jobId = jobId != null ? jobId : ColonistJob.UNEMPLOYED.getId();
        this.skillLevel = Math.max(1, skillLevel);
        this.deathPos = deathPos != null ? deathPos.immutable() : BlockPos.ZERO;
        this.cause = cause != null ? cause : "Unknown";
        this.worldDay = Math.max(0L, worldDay);
    }

    public String getColonistName() {
        return colonistName;
    }

    public String getJobId() {
        return jobId;
    }

    public int getSkillLevel() {
        return skillLevel;
    }

    public BlockPos getDeathPos() {
        return deathPos;
    }

    public String getCause() {
        return cause;
    }

    public long getWorldDay() {
        return worldDay;
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("ColonistName", colonistName);
        nbt.putString("JobId", jobId);
        nbt.putInt("SkillLevel", skillLevel);
        nbt.putLong("DeathPos", deathPos.asLong());
        nbt.putString("Cause", cause);
        nbt.putLong("WorldDay", worldDay);
        return nbt;
    }

    public static DeathRecord fromNbt(CompoundTag nbt) {
        return new DeathRecord(
                nbt.getStringOr("ColonistName", "Colonist"),
                nbt.getStringOr("JobId", ColonistJob.UNEMPLOYED.getId()),
                nbt.getIntOr("SkillLevel", 1),
                BlockPos.of(nbt.getLongOr("DeathPos", 0L)),
                nbt.getStringOr("Cause", "Unknown"),
                nbt.getLongOr("WorldDay", 0L)
        );
    }
}
