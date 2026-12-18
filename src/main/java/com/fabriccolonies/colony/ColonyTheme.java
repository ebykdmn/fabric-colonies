package com.fabriccolonies.colony;

import net.minecraft.network.chat.Component;

/**
 * Pure-vanilla architectural themes selectable per colony (zero custom building blocks needed).
 */
public enum ColonyTheme {
    OAK("oak"),
    SPRUCE("spruce"),
    BIRCH("birch"),
    STONE("stone"),
    DESERT("desert");

    private final String id;

    ColonyTheme(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public String getTranslationKey() {
        return "theme.fabriccolonies." + id;
    }

    public Component getDisplayName() {
        return Component.translatable(getTranslationKey());
    }

    public ColonyTheme next() {
        ColonyTheme[] all = values();
        return all[(this.ordinal() + 1) % all.length];
    }

    public static ColonyTheme byId(String id) {
        if (id == null || id.isBlank()) return OAK;
        for (ColonyTheme t : values()) {
            if (t.id.equalsIgnoreCase(id) || t.name().equalsIgnoreCase(id)) {
                return t;
            }
        }
        return OAK;
    }

    public static ColonyTheme byOrdinal(int ordinal) {
        ColonyTheme[] all = values();
        if (ordinal < 0 || ordinal >= all.length) return OAK;
        return all[ordinal];
    }
}
