package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

public record ColonySyncPayload(List<HutEntry> huts, List<ColonyArea> areas, List<WorkZoneEntry> workZones) {
    public record HutEntry(BlockPos pos, String hutTypeId, int footprintSize) {}

    public record ColonyArea(BlockPos center, int radius) {}

    public record WorkZoneEntry(BlockPos center, int radius, String hutTypeId) {}

    public static final Identifier CHANNEL_ID = new Identifier(FabricColoniesMod.MOD_ID, "colony_sync");

    public PacketByteBuf toBuf() {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(huts.size());
        for (HutEntry h : huts) {
            buf.writeBlockPos(h.pos());
            buf.writeString(h.hutTypeId());
            buf.writeVarInt(h.footprintSize());
        }
        buf.writeVarInt(areas.size());
        for (ColonyArea a : areas) {
            buf.writeBlockPos(a.center());
            buf.writeVarInt(a.radius());
        }
        buf.writeVarInt(workZones.size());
        for (WorkZoneEntry z : workZones) {
            buf.writeBlockPos(z.center());
            buf.writeVarInt(z.radius());
            buf.writeString(z.hutTypeId());
        }
        return buf;
    }

    public static ColonySyncPayload read(PacketByteBuf buf) {
        int hutCount = buf.readVarInt();
        List<HutEntry> huts = new ArrayList<>(hutCount);
        for (int i = 0; i < hutCount; i++) {
            huts.add(new HutEntry(buf.readBlockPos(), buf.readString(), buf.readVarInt()));
        }
        int areaCount = buf.readVarInt();
        List<ColonyArea> areas = new ArrayList<>(areaCount);
        for (int i = 0; i < areaCount; i++) {
            areas.add(new ColonyArea(buf.readBlockPos(), buf.readVarInt()));
        }
        int zoneCount = buf.readVarInt();
        List<WorkZoneEntry> zones = new ArrayList<>(zoneCount);
        for (int i = 0; i < zoneCount; i++) {
            zones.add(new WorkZoneEntry(buf.readBlockPos(), buf.readVarInt(), buf.readString()));
        }
        return new ColonySyncPayload(huts, areas, zones);
    }
}
