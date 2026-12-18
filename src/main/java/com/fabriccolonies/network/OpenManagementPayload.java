package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record OpenManagementPayload(
        int mode,
        BlockPos hutPos,
        String colonyName,
        List<ColonistEntry> colonists,
        List<ZoneEntry> zones,
        List<RequestEntry> requests,
        List<DeathEntry> deaths,
        int postboxCount,
        List<String> availableJobIds
) implements CustomPayload {
    public static final int MODE_REQUESTS = 1;
    public static final int MODE_GUARD_ASSIGN = 2;
    public static final int MODE_MINE_ASSIGN = 3;
    public static final int MODE_LUMBER_ASSIGN = 4;
    public static final int MODE_STATS = 5;
    public static final int MODE_HERDER_ASSIGN = 6;
    public static final int MODE_CITIZENS = 7;

    public static final UUID ZERO_UUID = new UUID(0L, 0L);

    public record ColonistEntry(
            UUID uuid,
            String name,
            String jobId,
            UUID protectTargetUuid,
            int assignedZoneId,
            boolean workWithoutGuard,
            int skillLevel,
            String activityKey,
            int hp,
            int maxHp,
            int hunger,
            int bagUsed,
            BlockPos pos
    ) {
        public static final PacketCodec<RegistryByteBuf, ColonistEntry> CODEC = PacketCodec.of(
                (c, buf) -> {
                    Uuids.PACKET_CODEC.encode(buf, c.uuid());
                    PacketCodecs.STRING.encode(buf, c.name());
                    PacketCodecs.STRING.encode(buf, c.jobId());
                    Uuids.PACKET_CODEC.encode(buf, c.protectTargetUuid());
                    PacketCodecs.VAR_INT.encode(buf, c.assignedZoneId());
                    PacketCodecs.BOOL.encode(buf, c.workWithoutGuard());
                    PacketCodecs.VAR_INT.encode(buf, c.skillLevel());
                    PacketCodecs.STRING.encode(buf, c.activityKey());
                    PacketCodecs.VAR_INT.encode(buf, c.hp());
                    PacketCodecs.VAR_INT.encode(buf, c.maxHp());
                    PacketCodecs.VAR_INT.encode(buf, c.hunger());
                    PacketCodecs.VAR_INT.encode(buf, c.bagUsed());
                    BlockPos.PACKET_CODEC.encode(buf, c.pos());
                },
                buf -> new ColonistEntry(
                        Uuids.PACKET_CODEC.decode(buf),
                        PacketCodecs.STRING.decode(buf),
                        PacketCodecs.STRING.decode(buf),
                        Uuids.PACKET_CODEC.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.BOOL.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.STRING.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        BlockPos.PACKET_CODEC.decode(buf)
                )
        );
    }

    public record ZoneEntry(int id, int displayNumber, String kind, BlockPos center, int radius,
                            int keepCows, int keepSheep, int keepPigs, int keepChickens,
                            int mineMode, int mineDepth, boolean mineVertical, String facingName) {
        public static final PacketCodec<RegistryByteBuf, ZoneEntry> CODEC = PacketCodec.of(
                (z, buf) -> {
                    PacketCodecs.VAR_INT.encode(buf, z.id());
                    PacketCodecs.VAR_INT.encode(buf, z.displayNumber());
                    PacketCodecs.STRING.encode(buf, z.kind());
                    BlockPos.PACKET_CODEC.encode(buf, z.center());
                    PacketCodecs.VAR_INT.encode(buf, z.radius());
                    PacketCodecs.VAR_INT.encode(buf, z.keepCows());
                    PacketCodecs.VAR_INT.encode(buf, z.keepSheep());
                    PacketCodecs.VAR_INT.encode(buf, z.keepPigs());
                    PacketCodecs.VAR_INT.encode(buf, z.keepChickens());
                    PacketCodecs.VAR_INT.encode(buf, z.mineMode());
                    PacketCodecs.VAR_INT.encode(buf, z.mineDepth());
                    PacketCodecs.BOOL.encode(buf, z.mineVertical());
                    PacketCodecs.STRING.encode(buf, z.facingName());
                },
                buf -> new ZoneEntry(
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.STRING.decode(buf),
                        BlockPos.PACKET_CODEC.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.VAR_INT.decode(buf),
                        PacketCodecs.BOOL.decode(buf),
                        PacketCodecs.STRING.decode(buf)
                )
        );
    }

    public record RequestEntry(int id, String colonistName, String jobId, String requestKey, String detail, boolean resolved) {
        public static final PacketCodec<RegistryByteBuf, RequestEntry> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, RequestEntry::id,
                PacketCodecs.STRING, RequestEntry::colonistName,
                PacketCodecs.STRING, RequestEntry::jobId,
                PacketCodecs.STRING, RequestEntry::requestKey,
                PacketCodecs.STRING, RequestEntry::detail,
                PacketCodecs.BOOL, RequestEntry::resolved,
                RequestEntry::new
        );
    }

    public record DeathEntry(String colonistName, String jobId, int skillLevel, BlockPos pos, String cause, long worldDay) {
        public static final PacketCodec<RegistryByteBuf, DeathEntry> CODEC = PacketCodec.tuple(
                PacketCodecs.STRING, DeathEntry::colonistName,
                PacketCodecs.STRING, DeathEntry::jobId,
                PacketCodecs.VAR_INT, DeathEntry::skillLevel,
                BlockPos.PACKET_CODEC, DeathEntry::pos,
                PacketCodecs.STRING, DeathEntry::cause,
                PacketCodecs.VAR_LONG, DeathEntry::worldDay,
                DeathEntry::new
        );
    }

    public static final CustomPayload.Id<OpenManagementPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FabricColoniesMod.MOD_ID, "open_management"));

    private static final PacketCodec<RegistryByteBuf, List<ColonistEntry>> COLONIST_LIST = ColonistEntry.CODEC.collect(PacketCodecs.toList());
    private static final PacketCodec<RegistryByteBuf, List<ZoneEntry>> ZONE_LIST = ZoneEntry.CODEC.collect(PacketCodecs.toList());
    private static final PacketCodec<RegistryByteBuf, List<RequestEntry>> REQUEST_LIST = RequestEntry.CODEC.collect(PacketCodecs.toList());
    private static final PacketCodec<RegistryByteBuf, List<DeathEntry>> DEATH_LIST = DeathEntry.CODEC.collect(PacketCodecs.toList());
    private static final PacketCodec<io.netty.buffer.ByteBuf, List<String>> STRING_LIST = PacketCodecs.STRING.collect(PacketCodecs.toList());

    public static final PacketCodec<RegistryByteBuf, OpenManagementPayload> CODEC = PacketCodec.of(
            (val, buf) -> {
                PacketCodecs.VAR_INT.encode(buf, val.mode());
                BlockPos.PACKET_CODEC.encode(buf, val.hutPos());
                PacketCodecs.STRING.encode(buf, val.colonyName());
                COLONIST_LIST.encode(buf, val.colonists());
                ZONE_LIST.encode(buf, val.zones());
                REQUEST_LIST.encode(buf, val.requests());
                DEATH_LIST.encode(buf, val.deaths());
                PacketCodecs.VAR_INT.encode(buf, val.postboxCount());
                STRING_LIST.encode(buf, val.availableJobIds());
            },
            buf -> new OpenManagementPayload(
                    PacketCodecs.VAR_INT.decode(buf),
                    BlockPos.PACKET_CODEC.decode(buf),
                    PacketCodecs.STRING.decode(buf),
                    new ArrayList<>(COLONIST_LIST.decode(buf)),
                    new ArrayList<>(ZONE_LIST.decode(buf)),
                    new ArrayList<>(REQUEST_LIST.decode(buf)),
                    new ArrayList<>(DEATH_LIST.decode(buf)),
                    PacketCodecs.VAR_INT.decode(buf),
                    new ArrayList<>(STRING_LIST.decode(buf))
            )
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
