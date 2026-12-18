package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

public record ColonySyncPayload(List<HutEntry> huts, List<ColonyArea> areas, List<WorkZoneEntry> workZones) implements CustomPacketPayload {
    public record HutEntry(BlockPos pos, String hutTypeId, int footprintSize) {
        public static final StreamCodec<RegistryFriendlyByteBuf, HutEntry> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, HutEntry::pos,
                ByteBufCodecs.STRING_UTF8, HutEntry::hutTypeId,
                ByteBufCodecs.VAR_INT, HutEntry::footprintSize,
                HutEntry::new
        );
    }

    public record ColonyArea(BlockPos center, int radius) {
        public static final StreamCodec<RegistryFriendlyByteBuf, ColonyArea> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, ColonyArea::center,
                ByteBufCodecs.VAR_INT, ColonyArea::radius,
                ColonyArea::new
        );
    }

    public record WorkZoneEntry(BlockPos center, int radius, String hutTypeId) {
        public static final StreamCodec<RegistryFriendlyByteBuf, WorkZoneEntry> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, WorkZoneEntry::center,
                ByteBufCodecs.VAR_INT, WorkZoneEntry::radius,
                ByteBufCodecs.STRING_UTF8, WorkZoneEntry::hutTypeId,
                WorkZoneEntry::new
        );
    }

    public static final CustomPacketPayload.Type<ColonySyncPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "colony_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ColonySyncPayload> CODEC = StreamCodec.composite(
            HutEntry.CODEC.apply(ByteBufCodecs.list()), ColonySyncPayload::huts,
            ColonyArea.CODEC.apply(ByteBufCodecs.list()), ColonySyncPayload::areas,
            WorkZoneEntry.CODEC.apply(ByteBufCodecs.list()), ColonySyncPayload::workZones,
            (huts, areas, zones) -> new ColonySyncPayload(new ArrayList<>(huts), new ArrayList<>(areas), new ArrayList<>(zones))
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
