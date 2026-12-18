package com.fabriccolonies.colony;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public enum ColonistJob {
    UNEMPLOYED("unemployed", "citizen", () -> Items.AIR),
    BUILDER("builder", "builder", () -> Items.IRON_SHOVEL),
    LUMBERJACK("lumberjack", "lumberjack", () -> Items.IRON_AXE),
    MINER("miner", "miner", () -> Items.IRON_PICKAXE),
    FARMER("farmer", "farmer", () -> Items.IRON_HOE),
    GUARD("guard", "guard", () -> Items.IRON_SWORD),
    COURIER("courier", "courier", () -> Items.CHEST),
    FISHERMAN("fisherman", "fisherman", () -> Items.FISHING_ROD),
    COOK("cook", "cook", () -> Items.BREAD),
    HERDER("herder", "herder", () -> Items.SHEARS),
    BLACKSMITH("blacksmith", "blacksmith", () -> Items.IRON_PICKAXE);

    private final String id;
    private final String skinName;
    private final Supplier<Item> defaultToolSupplier;

    ColonistJob(String id, String skinName, Supplier<Item> defaultToolSupplier) {
        this.id = id;
        this.skinName = skinName;
        this.defaultToolSupplier = defaultToolSupplier;
    }

    public String getId() {
        return id;
    }

    public String getSkinName() {
        return skinName;
    }

    public Item getDefaultTool() {
        return defaultToolSupplier.get();
    }

    public String getTranslationKey() {
        return "job.fabriccolonies." + id;
    }

    public Component getDisplayName() {
        return Component.translatable(getTranslationKey());
    }

    public static ColonistJob byId(String id) {
        for (ColonistJob job : values()) {
            if (job.id.equalsIgnoreCase(id)) {
                return job;
            }
        }
        return UNEMPLOYED;
    }
}
