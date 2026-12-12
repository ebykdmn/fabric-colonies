package com.fabriccolonies.colony;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;

public class BuildOrder {
    private final BlockPos hutPos;
    private final HutType hutType;
    private final int targetLevel;
    private int currentStep;
    private int totalSteps;

    public BuildOrder(BlockPos hutPos, HutType hutType, int targetLevel, int currentStep, int totalSteps) {
        this.hutPos = hutPos.toImmutable();
        this.hutType = hutType;
        this.targetLevel = Math.max(1, Math.min(hutType.getMaxLevel(), targetLevel));
        this.currentStep = Math.max(0, currentStep);
        this.totalSteps = Math.max(1, totalSteps);
    }

    public BlockPos getHutPos() {
        return hutPos;
    }

    public HutType getHutType() {
        return hutType;
    }

    public int getTargetLevel() {
        return targetLevel;
    }

    public int getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(int currentStep) {
        this.currentStep = Math.max(0, currentStep);
    }

    public int getTotalSteps() {
        return totalSteps;
    }

    public void setTotalSteps(int totalSteps) {
        this.totalSteps = Math.max(1, totalSteps);
    }

    public int getPercentComplete() {
        return Math.min(100, (currentStep * 100) / Math.max(1, totalSteps));
    }

    public boolean isComplete() {
        return currentStep >= totalSteps;
    }

    public NbtCompound toNbt() {
        NbtCompound nbt = new NbtCompound();
        nbt.putLong("HutPos", hutPos.asLong());
        nbt.putString("HutType", hutType.getBlockId());
        nbt.putInt("TargetLevel", targetLevel);
        nbt.putInt("CurrentStep", currentStep);
        nbt.putInt("TotalSteps", totalSteps);
        return nbt;
    }

    public static BuildOrder fromNbt(NbtCompound nbt) {
        return new BuildOrder(
                BlockPos.fromLong(nbt.getLong("HutPos")),
                HutType.byId(nbt.getString("HutType")),
                nbt.getInt("TargetLevel"),
                nbt.getInt("CurrentStep"),
                Math.max(1, nbt.getInt("TotalSteps"))
        );
    }
}
