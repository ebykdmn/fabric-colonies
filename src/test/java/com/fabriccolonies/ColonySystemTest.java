package com.fabriccolonies;

import com.fabriccolonies.colony.*;
import com.fabriccolonies.config.ColonyConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ColonySystemTest {

    @BeforeEach
    void resetConfig() {
        ColonyConfig.setForTesting(new ColonyConfig());
    }

    @Test
    void testColonyRadiusAndCitizenCapScaling() {
        ColonyData colony = new ColonyData(1, "Test Kolonisi", UUID.randomUUID(), "Elif", new BlockPos(100, 64, 100));
        colony.getHuts().put(new BlockPos(100, 64, 100), new HutRecord(new BlockPos(100, 64, 100), HutType.TOWN_HALL, 1, null));

        assertEquals(64, colony.getRadius());
        assertEquals(4, colony.getCitizenCap());
        assertTrue(colony.contains(new BlockPos(150, 64, 100)));
        assertFalse(colony.contains(new BlockPos(200, 64, 100)));

        // Upgrade Town Hall to Lv 3 (+24 radius, +4 cap) and add a Lv 2 Citizen House (+4 cap)
        colony.getHut(new BlockPos(100, 64, 100)).setLevel(3);
        colony.getHuts().put(new BlockPos(110, 64, 100), new HutRecord(new BlockPos(110, 64, 100), HutType.CITIZEN_HOUSE, 2, null));

        assertEquals(88, colony.getRadius());
        assertEquals(12, colony.getCitizenCap());
    }

    @Test
    void testColonyNbtRoundTrip() {
        UUID owner = UUID.randomUUID();
        UUID colonist = UUID.randomUUID();
        ColonyData original = new ColonyData(7, "Anadolu Koyu", owner, "Elif", new BlockPos(-50, 70, 200));
        original.setFreeBuildMode(true);
        original.getHuts().put(new BlockPos(-50, 70, 200), new HutRecord(new BlockPos(-50, 70, 200), HutType.TOWN_HALL, 2, null));
        original.getHuts().put(new BlockPos(-40, 70, 205), new HutRecord(new BlockPos(-40, 70, 205), HutType.BUILDER, 1, colonist));
        original.getBuildQueue().add(new BuildOrder(new BlockPos(-40, 70, 205), HutType.BUILDER, 2, 15, 60));
        original.getColonistUuids().add(colonist);

        NbtCompound nbt = original.toNbt();
        ColonyData restored = ColonyData.fromNbt(nbt);

        assertEquals(7, restored.getId());
        assertEquals("Anadolu Koyu", restored.getName());
        assertEquals(owner, restored.getOwnerUuid());
        assertTrue(restored.isFreeBuildMode());
        assertEquals(2, restored.getHuts().size());
        assertEquals(1, restored.getBuildQueue().size());
        assertEquals(25, restored.getBuildQueue().get(0).getPercentComplete());
        assertTrue(restored.getColonistUuids().contains(colonist));
    }

    @Test
    void testColonyManagerLifecycleAndDistanceRules() {
        ColonyManager manager = new ColonyManager();
        UUID owner = UUID.randomUUID();
        ColonyData first = manager.createColony(owner, "Elif", new BlockPos(0, 64, 0), "Ilk Koloni");

        assertTrue(manager.isTooCloseToExistingColony(new BlockPos(50, 64, 50)));
        assertFalse(manager.isTooCloseToExistingColony(new BlockPos(200, 64, 0)));
        assertEquals(first, manager.findColonyAt(new BlockPos(10, 64, 10)));
        assertEquals(1, manager.findColoniesByOwner(owner).size());

        BlockPos builderPos = new BlockPos(12, 64, 0);
        HutRecord hut = manager.registerHut(first, builderPos, HutType.BUILDER);
        assertEquals(0, hut.getLevel());
        assertTrue(hut.canUpgrade());

        manager.unregisterHut(first, builderPos);
        assertNull(first.getHut(builderPos));

        assertTrue(manager.deleteColony(first.getId()));
        assertTrue(manager.getAllColonies().isEmpty());
    }

    @Test
    void testHutTypesAndJobMetadata() {
        assertEquals(8, HutType.values().length);
        for (HutType type : HutType.values()) {
            assertEquals(type, HutType.byId(type.getBlockId()));
            assertTrue(type.getFootprintSize() == 5 || type.getFootprintSize() == 7);
            assertEquals(5, type.getMaxLevel());
        }
        assertFalse(HutType.TOWN_HALL.needsWorker());
        assertFalse(HutType.CITIZEN_HOUSE.needsWorker());
        assertTrue(HutType.BUILDER.needsWorker());
        assertTrue(HutType.GUARD_TOWER.needsWorker());
        assertEquals(ColonistJob.BUILDER, HutType.BUILDER.getJob());
        assertEquals(ColonistJob.COURIER, HutType.WAREHOUSE.getJob());
    }

    @Test
    void testConfigSanitization() {
        ColonyConfig cfg = new ColonyConfig();
        cfg.baseColonyRadius = 5;
        cfg.maxColonyCitizens = 500;
        cfg.builderTicksPerBlock = 0;
        cfg.sanitize();

        assertEquals(24, cfg.baseColonyRadius);
        assertEquals(100, cfg.maxColonyCitizens);
        assertEquals(2, cfg.builderTicksPerBlock);
    }

    @Test
    void testBuildOrderProgressAndCompletion() {
        BuildOrder order = new BuildOrder(new BlockPos(10, 64, 10), HutType.GUARD_TOWER, 3, 0, 80);
        assertEquals(0, order.getPercentComplete());
        assertFalse(order.isComplete());

        order.setCurrentStep(40);
        assertEquals(50, order.getPercentComplete());
        assertFalse(order.isComplete());

        order.setCurrentStep(80);
        assertEquals(100, order.getPercentComplete());
        assertTrue(order.isComplete());
    }
}
