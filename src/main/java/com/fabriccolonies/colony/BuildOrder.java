package com.fabriccolonies.colony;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public class BuildOrder {
    private final BlockPos hutPos;
    private final HutType hutType;
    private final int targetLevel;
    private int currentStep;
    private int totalSteps;
    @Nullable
    private UUID assignedBuilderUuid;

    public BuildOrder(BlockPos hutPos, HutType hutType, int targetLevel, int currentStep, int totalSteps) {
        this(hutPos, hutType, targetLevel, currentStep, totalSteps, null);
    }

    public BuildOrder(BlockPos hutPos, HutType hutType, int targetLevel, int currentStep, int totalSteps, @Nullable UUID assignedBuilderUuid) {
        this.hutPos = hutPos.immutable();
        this.hutType = hutType;
        this.targetLevel = Math.max(1, Math.min(hutType.getMaxLevel(), targetLevel));
        this.currentStep = Math.max(0, currentStep);
        this.totalSteps = Math.max(1, totalSteps);
        this.assignedBuilderUuid = assignedBuilderUuid;
    }

    public BlockPos getHutPos() { return hutPos; }
    public HutType getHutType() { return hutType; }
    public int getTargetLevel() { return targetLevel; }
    public int getCurrentStep() { return currentStep; }
    public void setCurrentStep(int currentStep) { this.currentStep = Math.max(0, currentStep); }
    public int getTotalSteps() { return totalSteps; }
    public void setTotalSteps(int totalSteps) { this.totalSteps = Math.max(1, totalSteps); }
    @Nullable
    public UUID getAssignedBuilderUuid() { return assignedBuilderUuid; }
    public void setAssignedBuilderUuid(@Nullable UUID assignedBuilderUuid) { this.assignedBuilderUuid = assignedBuilderUuid; }

    public int getPercentComplete() {
        return Math.min(100, (currentStep * 100) / Math.max(1, totalSteps));
    }

    public boolean isComplete() {
        return currentStep >= totalSteps;
    }

    public CompoundTag toNbt() {
        CompoundTag nbt = new CompoundTag();
        nbt.putLong("HutPos", hutPos.asLong());
        nbt.putString("HutType", hutType.getBlockId());
        nbt.putInt("TargetLevel", targetLevel);
        nbt.putInt("CurrentStep", currentStep);
        nbt.putInt("TotalSteps", totalSteps);
        if (assignedBuilderUuid != null) {
            nbt.putString("AssignedBuilder", assignedBuilderUuid.toString());
        }
        return nbt;
    }

    public static BuildOrder fromNbt(CompoundTag nbt) {
        return new BuildOrder(
                BlockPos.of(nbt.getLongOr("HutPos", 0L)),
                HutType.byId(nbt.getStringOr("HutType", "town_hall_hut")),
                nbt.getIntOr("TargetLevel", 1),
                nbt.getIntOr("CurrentStep", 0),
                Math.max(1, nbt.getIntOr("TotalSteps", 1)),
                HutRecord.parseUuidSafe(nbt.getStringOr("AssignedBuilder", ""))
        );
    }
}
