package com.fabriccolonies.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ColonyConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("Fabric Colonies");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ColonyConfig INSTANCE = new ColonyConfig();

    public int baseColonyRadius = 64;
    public int radiusPerTownHallLevel = 12;
    public int minDistanceBetweenColonies = 140;
    public int baseCitizenCap = 4;
    public int citizensPerHouseLevel = 2;
    public int maxColonyCitizens = 40;
    public boolean requireBuildingMaterials = true;
    public int builderTicksPerBlock = 8;
    public int workerActionIntervalTicks = 60;
    public boolean autoRecruitCitizens = true;
    public boolean guardsProtectFriendlyVillagers = true;
    public boolean allowFriendlyFireOnColonists = false;

    public static ColonyConfig get() {
        return INSTANCE;
    }

    public static void setForTesting(ColonyConfig config) {
        INSTANCE = config != null ? config : new ColonyConfig();
    }

    public static void load() {
        Path configPath = getConfigPath();
        if (Files.exists(configPath)) {
            try {
                String json = Files.readString(configPath);
                ColonyConfig loaded = GSON.fromJson(json, ColonyConfig.class);
                if (loaded != null) {
                    loaded.sanitize();
                    INSTANCE = loaded;
                }
            } catch (Exception e) {
                LOGGER.warn("Failed to load fabriccolonies.json, using defaults: {}", e.getMessage());
                INSTANCE = new ColonyConfig();
            }
        }
        save();
    }

    public static void save() {
        try {
            Path configPath = getConfigPath();
            Files.createDirectories(configPath.getParent());
            Files.writeString(configPath, GSON.toJson(INSTANCE));
        } catch (IOException e) {
            LOGGER.warn("Failed to save fabriccolonies.json: {}", e.getMessage());
        }
    }

    public void sanitize() {
        baseColonyRadius = Math.max(24, Math.min(256, baseColonyRadius));
        radiusPerTownHallLevel = Math.max(0, Math.min(32, radiusPerTownHallLevel));
        minDistanceBetweenColonies = Math.max(48, Math.min(512, minDistanceBetweenColonies));
        baseCitizenCap = Math.max(1, Math.min(20, baseCitizenCap));
        citizensPerHouseLevel = Math.max(1, Math.min(6, citizensPerHouseLevel));
        maxColonyCitizens = Math.max(baseCitizenCap, Math.min(100, maxColonyCitizens));
        builderTicksPerBlock = Math.max(2, Math.min(60, builderTicksPerBlock));
        workerActionIntervalTicks = Math.max(20, Math.min(200, workerActionIntervalTicks));
    }

    private static Path getConfigPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("fabriccolonies.json");
    }
}
