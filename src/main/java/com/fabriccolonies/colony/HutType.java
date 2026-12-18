package com.fabriccolonies.colony;

import net.minecraft.network.chat.Component;

public enum HutType {
    TOWN_HALL("town_hall_hut", ColonistJob.UNEMPLOYED, 7, 5, false),
    BUILDER("builder_hut", ColonistJob.BUILDER, 5, 5, true),
    LUMBERJACK("lumberjack_hut", ColonistJob.LUMBERJACK, 5, 5, true),
    MINER("miner_hut", ColonistJob.MINER, 5, 5, true),
    FARMER("farmer_hut", ColonistJob.FARMER, 5, 5, true),
    GUARD_TOWER("guard_tower_hut", ColonistJob.GUARD, 5, 5, true),
    CITIZEN_HOUSE("citizen_house_hut", ColonistJob.UNEMPLOYED, 5, 5, false),
    WAREHOUSE("warehouse_hut", ColonistJob.COURIER, 7, 5, true),
    FISHERMAN("fisherman_hut", ColonistJob.FISHERMAN, 5, 5, true),
    COOK("cook_hut", ColonistJob.COOK, 5, 5, true),
    HERDER("herder_hut", ColonistJob.HERDER, 5, 5, true),
    BLACKSMITH("blacksmith_hut", ColonistJob.BLACKSMITH, 5, 5, true);

    private final String blockId;
    private final ColonistJob job;
    private final int footprintSize;
    private final int maxLevel;
    private final boolean needsWorker;

    HutType(String blockId, ColonistJob job, int footprintSize, int maxLevel, boolean needsWorker) {
        this.blockId = blockId;
        this.job = job;
        this.footprintSize = footprintSize;
        this.maxLevel = maxLevel;
        this.needsWorker = needsWorker;
    }

    public String getBlockId() {
        return blockId;
    }

    public ColonistJob getJob() {
        return job;
    }

    public int getFootprintSize() {
        return footprintSize;
    }

    public int getMaxLevel() {
        return maxLevel;
    }

    public boolean needsWorker() {
        return needsWorker;
    }

    public String getTranslationKey() {
        return "block.fabriccolonies." + blockId;
    }

    public Component getDisplayName() {
        return Component.translatable(getTranslationKey());
    }

    public static HutType byId(String id) {
        for (HutType type : values()) {
            if (type.blockId.equalsIgnoreCase(id) || type.name().equalsIgnoreCase(id)) {
                return type;
            }
        }
        return TOWN_HALL;
    }
}
