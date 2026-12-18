package com.fabriccolonies;

import com.fabriccolonies.colony.*;
import com.fabriccolonies.config.ColonyConfig;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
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
        original.setTheme(ColonyTheme.SPRUCE);
        original.getHuts().put(new BlockPos(-50, 70, 200), new HutRecord(new BlockPos(-50, 70, 200), HutType.TOWN_HALL, 2, null, Direction.WEST));
        original.getHuts().put(new BlockPos(-40, 70, 205), new HutRecord(new BlockPos(-40, 70, 205), HutType.BUILDER, 1, colonist));
        original.getBuildQueue().add(new BuildOrder(new BlockPos(-40, 70, 205), HutType.BUILDER, 2, 15, 60));
        original.getColonistUuids().add(colonist);

        NbtCompound nbt = original.toNbt();
        ColonyData restored = ColonyData.fromNbt(nbt);

        assertEquals(7, restored.getId());
        assertEquals("Anadolu Koyu", restored.getName());
        assertEquals(owner, restored.getOwnerUuid());
        assertTrue(restored.isFreeBuildMode());
        assertEquals(ColonyTheme.SPRUCE, restored.getTheme());
        assertEquals(Direction.WEST, restored.getHut(new BlockPos(-50, 70, 200)).getFacing());
        assertEquals(new BlockPos(-52, 70, 200), restored.getHut(new BlockPos(-50, 70, 200)).getFrontPos(2));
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
        assertEquals(12, HutType.values().length);
        for (HutType type : HutType.values()) {
            assertEquals(type, HutType.byId(type.getBlockId()));
            assertTrue(type.getFootprintSize() == 5 || type.getFootprintSize() == 7);
            assertEquals(5, type.getMaxLevel());
        }
        assertFalse(HutType.TOWN_HALL.needsWorker());
        assertFalse(HutType.CITIZEN_HOUSE.needsWorker());
        assertTrue(HutType.BUILDER.needsWorker());
        assertTrue(HutType.GUARD_TOWER.needsWorker());
        assertTrue(HutType.FISHERMAN.needsWorker());
        assertTrue(HutType.COOK.needsWorker());
        assertTrue(HutType.HERDER.needsWorker());
        assertTrue(HutType.BLACKSMITH.needsWorker());
        assertEquals(ColonistJob.BUILDER, HutType.BUILDER.getJob());
        assertEquals(ColonistJob.COURIER, HutType.WAREHOUSE.getJob());
        assertEquals(ColonistJob.FISHERMAN, HutType.FISHERMAN.getJob());
        assertEquals(ColonistJob.COOK, HutType.COOK.getJob());
        assertEquals(ColonistJob.HERDER, HutType.HERDER.getJob());
        assertEquals(ColonistJob.BLACKSMITH, HutType.BLACKSMITH.getJob());
    }

    @Test
    void testThemeCycling() {
        ColonyTheme t = ColonyTheme.OAK;
        assertEquals(ColonyTheme.SPRUCE, t = t.next());
        assertEquals(ColonyTheme.BIRCH, t = t.next());
        assertEquals(ColonyTheme.STONE, t = t.next());
        assertEquals(ColonyTheme.DESERT, t = t.next());
        assertEquals(ColonyTheme.OAK, t.next());
        assertEquals(ColonyTheme.DESERT, ColonyTheme.byId("desert"));
        assertEquals(ColonyTheme.OAK, ColonyTheme.byId("unknown"));
    }

    @Test
    void testWorkAreaAndGuardEscortNbtRoundTrip() {
        HutRecord miner = new HutRecord(new BlockPos(10, 64, 10), HutType.MINER, 1, null, Direction.EAST);
        miner.setWorkAreaPos(new BlockPos(25, 64, 10));
        miner.setWorkAreaRadius(4);

        HutRecord restoredMiner = HutRecord.fromNbt(miner.toNbt());
        assertEquals(new BlockPos(25, 64, 10), restoredMiner.getWorkAreaPos());
        assertEquals(4, restoredMiner.getWorkAreaRadius());

        HutRecord guard = new HutRecord(new BlockPos(10, 64, 30), HutType.GUARD_TOWER, 1, null, Direction.NORTH);
        guard.setEscortMiner(true);
        HutRecord restoredGuard = HutRecord.fromNbt(guard.toNbt());
        assertTrue(restoredGuard.isEscortMiner());
    }

    @Test
    void testMinerSquarePerimeterStaircaseIsContinuous() {
        var ring = HutRecord.buildSquarePerimeter(4);
        assertEquals(32, ring.size());
        for (int i = 0; i < ring.size(); i++) {
            int[] a = ring.get(i);
            int[] b = ring.get((i + 1) % ring.size());
            int manhattan = Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]);
            assertEquals(1, manhattan, "Every staircase step must be exactly 1 block adjacent");
        }
    }

    @Test
    void testNumberedWorkZonesAndRequestBoardNbt() {
        UUID owner = UUID.randomUUID();
        UUID farmer = UUID.randomUUID();
        ColonyData colony = new ColonyData(1, "Vadi", owner, "Elif", new BlockPos(0, 64, 0));

        WorkZone m1 = colony.addWorkZone(WorkZone.KIND_MINE, new BlockPos(20, 64, 20), 4);
        WorkZone m2 = colony.addWorkZone(WorkZone.KIND_MINE, new BlockPos(-20, 64, 20), 4);
        WorkZone l1 = colony.addWorkZone(WorkZone.KIND_LUMBER, new BlockPos(40, 64, 0), 7);
        WorkZone p1 = colony.addWorkZone(WorkZone.KIND_PASTURE, new BlockPos(-30, 64, -30), 6);
        p1.setKeepCows(2);
        p1.setKeepSheep(6);
        p1.setKeepPigs(4);
        p1.setKeepChickens(10);
        assertEquals(1, m1.getDisplayNumber());
        assertEquals(2, m2.getDisplayNumber());
        // First Lumber & first Pasture MUST each start at #1 (never #3 or #4!)
        assertEquals(1, l1.getDisplayNumber());
        assertEquals(1, p1.getDisplayNumber());
        assertTrue(p1.isPasture());
        assertEquals(2, colony.getWorkZonesByKind(WorkZone.KIND_MINE).size());
        assertEquals(1, colony.getWorkZonesByKind(WorkZone.KIND_LUMBER).size());
        assertEquals(1, colony.getWorkZonesByKind(WorkZone.KIND_PASTURE).size());

        // Request deduplication (returns true ONLY on brand-new open -> zero chat spam!)
        assertTrue(colony.openRequest(farmer, "Emir", "farmer", "supply.fabriccolonies.seeds"));
        assertFalse(colony.openRequest(farmer, "Emir", "farmer", "supply.fabriccolonies.seeds"));
        assertEquals(1, colony.countOpenRequests());

        assertTrue(colony.openRequest(farmer, "Emir", "farmer", "supply.fabriccolonies.hoe", "1x Iron Hoe"));
        assertEquals(2, colony.countOpenRequests());

        assertTrue(colony.resolveRequest(farmer, "supply.fabriccolonies.hoe"));
        assertEquals(1, colony.countOpenRequests());

        // Pond zone + overlap guard + deletion
        WorkZone pond = colony.addWorkZone(WorkZone.KIND_POND, new BlockPos(30, 64, 30), 2);
        assertTrue(pond.isPond());
        colony.getHuts().put(new BlockPos(0, 64, 0), new HutRecord(new BlockPos(0, 64, 0), HutType.TOWN_HALL, 1, null));
        assertNotNull(colony.findOverlappingHutForZone(new BlockPos(5, 64, 5), 4));
        assertNull(colony.findOverlappingHutForZone(new BlockPos(30, 64, 30), 2));

        // NBT round-trip preserves zones, display numbers, details, and open+resolved requests
        ColonyData restored = ColonyData.fromNbt(colony.toNbt());
        assertEquals(5, restored.getWorkZones().size());
        assertEquals(1, restored.getWorkZoneById(l1.getId()).getDisplayNumber());
        WorkZone restoredPasture = restored.getWorkZoneById(p1.getId());
        assertEquals(2, restoredPasture.getKeepCows());
        assertEquals(6, restoredPasture.getKeepSheep());
        assertEquals(4, restoredPasture.getKeepPigs());
        assertEquals(10, restoredPasture.getKeepChickens());
        assertEquals(new BlockPos(20, 64, 20), restored.getWorkZoneById(1).getCenter());
        assertTrue(restored.removeWorkZone(2));
        assertEquals(4, restored.getWorkZones().size());
        assertEquals(2, restored.getRequests().size());
        assertEquals(1, restored.countOpenRequests());

        restored.clearResolvedRequests();
        assertEquals(1, restored.getRequests().size());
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

    @Test
    void testBuildingOverlapRequiresOneBlockRoofGap() {
        ColonyData colony = new ColonyData(1, "Overlap Test", UUID.randomUUID(), "Elif", new BlockPos(0, 64, 0));
        // 5x5 Citizen House at (20, 64, 20): roof spans [17..23]
        colony.getHuts().put(new BlockPos(20, 64, 20), new HutRecord(new BlockPos(20, 64, 20), HutType.CITIZEN_HOUSE, 1, null));

        // Adjacent at dx=5 (walls touching) -> BLOCKED
        assertNotNull(colony.findOverlappingHut(new BlockPos(25, 64, 20), HutType.CITIZEN_HOUSE));
        // Roof eaves touching at dx=7 (roof 23 meets roof 24, 0 air gap) -> BLOCKED
        assertNotNull(colony.findOverlappingHut(new BlockPos(27, 64, 20), HutType.CITIZEN_HOUSE));
        // 1 full empty block between roofs at dx=8 (roof 23, air at 24, roof 25) -> ALLOWED
        assertNull(colony.findOverlappingHut(new BlockPos(28, 64, 20), HutType.CITIZEN_HOUSE));
    }

    @Test
    void testDeathRecordsAndPostboxNbtPersistence() {
        ColonyData colony = new ColonyData(1, "Stats Test", UUID.randomUUID(), "Elif", new BlockPos(0, 64, 0));
        colony.addDeathRecord(new DeathRecord("Kerem", "miner", 3, new BlockPos(14, -54, -22), "Zombie", 12L));
        colony.registerPostbox(new BlockPos(4, 64, 5));
        colony.registerPostbox(new BlockPos(6, 64, 5));

        ColonyData restored = ColonyData.fromNbt(colony.toNbt());
        assertEquals(1, restored.getDeathRecords().size());
        DeathRecord dr = restored.getDeathRecords().get(0);
        assertEquals("Kerem", dr.getColonistName());
        assertEquals("Zombie", dr.getCause());
        assertEquals(new BlockPos(14, -54, -22), dr.getDeathPos());
        assertEquals(12L, dr.getWorldDay());
        assertEquals(2, restored.getPostboxPositions().size());
        assertTrue(restored.getPostboxPositions().contains(new BlockPos(4, 64, 5)));

        restored.unregisterPostbox(new BlockPos(4, 64, 5));
        assertEquals(1, restored.getPostboxPositions().size());
        restored.clearDeathRecords();
        assertTrue(restored.getDeathRecords().isEmpty());
    }

    @Test
    void testMineModesDepthFacingAndUniqueNamePool() {
        WorkZone mine = new WorkZone(1, 1, WorkZone.KIND_MINE, new BlockPos(10, 64, 10), 4);
        assertEquals(WorkZone.MINE_MODE_TUNNEL, mine.getMineMode());
        assertEquals(16, mine.getMineDepth());
        mine.cycleMineMode();
        assertEquals(WorkZone.MINE_MODE_ROOM, mine.getMineMode());
        mine.cycleMineMode();
        assertEquals(WorkZone.MINE_MODE_FLAT, mine.getMineMode());
        mine.cycleMineMode();
        assertEquals(WorkZone.MINE_MODE_STAIRS, mine.getMineMode());
        mine.adjustMineDepth(48);
        assertEquals(64, mine.getMineDepth());
        mine.cycleMineMode();
        assertEquals(WorkZone.MINE_MODE_QUARRY, mine.getMineMode());
        mine.setMineDepth(8);
        mine.setMineVertical(true);
        mine.setFacing(Direction.EAST);

        WorkZone restored = WorkZone.fromNbt(mine.toNbt());
        assertEquals(WorkZone.MINE_MODE_QUARRY, restored.getMineMode());
        assertEquals(8, restored.getMineDepth());
        assertTrue(restored.isMineVertical());
        assertEquals(Direction.EAST, restored.getFacing());

        // Verify unique Basic-Latin name pool (>100 unique names, zero duplicates across 100 recruits!)
        assertTrue(ColonistNames.NAMES.length >= 120);
        java.util.Set<String> used = new java.util.HashSet<>();
        net.minecraft.util.math.random.Random rng = net.minecraft.util.math.random.Random.create(42L);
        for (int i = 0; i < 100; i++) {
            String name = ColonistNames.pickUniqueName(used, rng);
            assertTrue(name.matches("[A-Za-z0-9 ]+"), "Name must be Basic Latin: " + name);
            assertTrue(used.add(name), "Duplicate name generated: " + name);
        }
    }
}
