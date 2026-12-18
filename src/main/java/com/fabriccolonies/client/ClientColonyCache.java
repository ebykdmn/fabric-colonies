package com.fabriccolonies.client;

import com.fabriccolonies.colony.HutType;
import com.fabriccolonies.config.ColonyConfig;
import com.fabriccolonies.network.ColonySyncPayload;
import net.minecraft.util.math.BlockPos;

import java.util.Collections;
import java.util.List;

public final class ClientColonyCache {
    private static volatile List<ColonySyncPayload.HutEntry> huts = Collections.emptyList();
    private static volatile List<ColonySyncPayload.ColonyArea> areas = Collections.emptyList();
    private static volatile List<ColonySyncPayload.WorkZoneEntry> workZones = Collections.emptyList();

    private ClientColonyCache() {}

    public static void update(ColonySyncPayload payload) {
        huts = List.copyOf(payload.huts());
        areas = List.copyOf(payload.areas());
        workZones = List.copyOf(payload.workZones());
    }

    public static void clear() {
        huts = Collections.emptyList();
        areas = Collections.emptyList();
        workZones = Collections.emptyList();
    }

    public static List<ColonySyncPayload.WorkZoneEntry> getWorkZones() {
        return workZones;
    }

    public static boolean isInsideAnyColony(BlockPos pos) {
        for (ColonySyncPayload.ColonyArea area : areas) {
            double dx = pos.getX() - area.center().getX();
            double dz = pos.getZ() - area.center().getZ();
            int r = area.radius();
            if (dx * dx + dz * dz <= (double) r * r) {
                return true;
            }
        }
        return false;
    }

    public static boolean isTooCloseToExistingColony(BlockPos pos) {
        int minDist = ColonyConfig.get().minDistanceBetweenColonies;
        double minDistSq = (double) minDist * minDist;
        for (ColonySyncPayload.ColonyArea area : areas) {
            if (area.center().getSquaredDistance(pos) < minDistSq) {
                return true;
            }
        }
        return false;
    }

    public static ColonySyncPayload.HutEntry findOverlappingHutForZone(BlockPos centerPos, int zoneRadius) {
        for (ColonySyncPayload.HutEntry existing : huts) {
            int existingRoofHalf = existing.footprintSize() / 2 + 1;
            int minDist = zoneRadius + existingRoofHalf + 1;
            int dx = Math.abs(centerPos.getX() - existing.pos().getX());
            int dz = Math.abs(centerPos.getZ() - existing.pos().getZ());
            if (dx <= minDist && dz <= minDist) {
                return existing;
            }
        }
        return null;
    }

    public static ColonySyncPayload.HutEntry findOverlappingHut(BlockPos candidatePos, HutType newType) {
        int newRoofHalf = newType.getFootprintSize() / 2 + 1;
        for (ColonySyncPayload.HutEntry existing : huts) {
            if (existing.pos().equals(candidatePos)) continue;
            int existingRoofHalf = existing.footprintSize() / 2 + 1;
            int minClearGap = newRoofHalf + existingRoofHalf + 1;
            int dx = Math.abs(candidatePos.getX() - existing.pos().getX());
            int dz = Math.abs(candidatePos.getZ() - existing.pos().getZ());
            if (dx <= minClearGap && dz <= minClearGap) {
                return existing;
            }
        }
        return null;
    }
}
