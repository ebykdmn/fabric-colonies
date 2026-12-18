package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight S2C sync of colony boundaries, hut positions, and player-assigned work zones
 * (Mining / Lumber squares) so the client can render real-time 3D previews.
 */
public record ColonySyncPayload(List<HutEntry> huts, List<ColonyArea> areas, List<WorkZoneEntry> workZones) implements CustomPayload {
    public record HutEntry(BlockPos pos, String hutTypeId, int footprintSize) {
        public static final PacketCodec<RegistryByteBuf, HutEntry> CODEC = PacketCodec.tuple(
                BlockPos.PACKET_CODEC, HutEntry::pos,
                PacketCodecs.STRING, HutEntry::hutTypeId,
                PacketCodecs.VAR_INT, HutEntry::footprintSize,
                HutEntry::new
        );
    }

    public record ColonyArea(BlockPos center, int radius) {
        public static final PacketCodec<RegistryByteBuf, ColonyArea> CODEC = PacketCodec.tuple(
                BlockPos.PACKET_CODEC, ColonyArea::center,
                PacketCodecs.VAR_INT, ColonyArea::radius,
                ColonyArea::new
        );
    }

    public record WorkZoneEntry(BlockPos center, int radius, String hutTypeId) {
        public static final PacketCodec<RegistryByteBuf, WorkZoneEntry> CODEC = PacketCodec.tuple(
                BlockPos.PACKET_CODEC, WorkZoneEntry::center,
                PacketCodecs.VAR_INT, WorkZoneEntry::radius,
                PacketCodecs.STRING, WorkZoneEntry::hutTypeId,
                WorkZoneEntry::new
        );
    }

    public static final CustomPayload.Id<ColonySyncPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FabricColoniesMod.MOD_ID, "colony_sync"));

    public static final PacketCodec<RegistryByteBuf, ColonySyncPayload> CODEC = PacketCodec.tuple(
            HutEntry.CODEC.collect(PacketCodecs.toList()), ColonySyncPayload::huts,
            ColonyArea.CODEC.collect(PacketCodecs.toList()), ColonySyncPayload::areas,
            WorkZoneEntry.CODEC.collect(PacketCodecs.toList()), ColonySyncPayload::workZones,
            (huts, areas, zones) -> new ColonySyncPayload(new ArrayList<>(huts), new ArrayList<>(areas), new ArrayList<>(zones))
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
