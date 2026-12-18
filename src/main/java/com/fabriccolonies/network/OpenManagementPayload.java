package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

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
) implements CustomPacketPayload {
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
        public static final StreamCodec<RegistryFriendlyByteBuf, ColonistEntry> CODEC = StreamCodec.of(
                (buf, c) -> {
                    UUIDUtil.STREAM_CODEC.encode(buf, c.uuid());
                    ByteBufCodecs.STRING_UTF8.encode(buf, c.name());
                    ByteBufCodecs.STRING_UTF8.encode(buf, c.jobId());
                    UUIDUtil.STREAM_CODEC.encode(buf, c.protectTargetUuid());
                    ByteBufCodecs.VAR_INT.encode(buf, c.assignedZoneId());
                    ByteBufCodecs.BOOL.encode(buf, c.workWithoutGuard());
                    ByteBufCodecs.VAR_INT.encode(buf, c.skillLevel());
                    ByteBufCodecs.STRING_UTF8.encode(buf, c.activityKey());
                    ByteBufCodecs.VAR_INT.encode(buf, c.hp());
                    ByteBufCodecs.VAR_INT.encode(buf, c.maxHp());
                    ByteBufCodecs.VAR_INT.encode(buf, c.hunger());
                    ByteBufCodecs.VAR_INT.encode(buf, c.bagUsed());
                    BlockPos.STREAM_CODEC.encode(buf, c.pos());
                },
                buf -> new ColonistEntry(
                        UUIDUtil.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.STRING_UTF8.decode(buf),
                        ByteBufCodecs.STRING_UTF8.decode(buf),
                        UUIDUtil.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.BOOL.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.STRING_UTF8.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        BlockPos.STREAM_CODEC.decode(buf)
                )
        );
    }

    public record ZoneEntry(int id, int displayNumber, String kind, BlockPos center, int radius,
                            int keepCows, int keepSheep, int keepPigs, int keepChickens,
                            int mineMode, int mineDepth, boolean mineVertical, String facingName) {
        public static final StreamCodec<RegistryFriendlyByteBuf, ZoneEntry> CODEC = StreamCodec.of(
                (buf, z) -> {
                    ByteBufCodecs.VAR_INT.encode(buf, z.id());
                    ByteBufCodecs.VAR_INT.encode(buf, z.displayNumber());
                    ByteBufCodecs.STRING_UTF8.encode(buf, z.kind());
                    BlockPos.STREAM_CODEC.encode(buf, z.center());
                    ByteBufCodecs.VAR_INT.encode(buf, z.radius());
                    ByteBufCodecs.VAR_INT.encode(buf, z.keepCows());
                    ByteBufCodecs.VAR_INT.encode(buf, z.keepSheep());
                    ByteBufCodecs.VAR_INT.encode(buf, z.keepPigs());
                    ByteBufCodecs.VAR_INT.encode(buf, z.keepChickens());
                    ByteBufCodecs.VAR_INT.encode(buf, z.mineMode());
                    ByteBufCodecs.VAR_INT.encode(buf, z.mineDepth());
                    ByteBufCodecs.BOOL.encode(buf, z.mineVertical());
                    ByteBufCodecs.STRING_UTF8.encode(buf, z.facingName());
                },
                buf -> new ZoneEntry(
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.STRING_UTF8.decode(buf),
                        BlockPos.STREAM_CODEC.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.VAR_INT.decode(buf),
                        ByteBufCodecs.BOOL.decode(buf),
                        ByteBufCodecs.STRING_UTF8.decode(buf)
                )
        );
    }

    public record RequestEntry(int id, String colonistName, String jobId, String requestKey, String detail, boolean resolved) {
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, RequestEntry::id,
                ByteBufCodecs.STRING_UTF8, RequestEntry::colonistName,
                ByteBufCodecs.STRING_UTF8, RequestEntry::jobId,
                ByteBufCodecs.STRING_UTF8, RequestEntry::requestKey,
                ByteBufCodecs.STRING_UTF8, RequestEntry::detail,
                ByteBufCodecs.BOOL, RequestEntry::resolved,
                RequestEntry::new
        );
    }

    public record DeathEntry(String colonistName, String jobId, int skillLevel, BlockPos pos, String cause, long worldDay) {
        public static final StreamCodec<RegistryFriendlyByteBuf, DeathEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, DeathEntry::colonistName,
                ByteBufCodecs.STRING_UTF8, DeathEntry::jobId,
                ByteBufCodecs.VAR_INT, DeathEntry::skillLevel,
                BlockPos.STREAM_CODEC, DeathEntry::pos,
                ByteBufCodecs.STRING_UTF8, DeathEntry::cause,
                ByteBufCodecs.VAR_LONG, DeathEntry::worldDay,
                DeathEntry::new
        );
    }

    public static final CustomPacketPayload.Type<OpenManagementPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "open_management"));

    private static final StreamCodec<RegistryFriendlyByteBuf, List<ColonistEntry>> COLONIST_LIST = ColonistEntry.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<ZoneEntry>> ZONE_LIST = ZoneEntry.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<RequestEntry>> REQUEST_LIST = RequestEntry.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<RegistryFriendlyByteBuf, List<DeathEntry>> DEATH_LIST = DeathEntry.CODEC.apply(ByteBufCodecs.list());
    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> STRING_LIST = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenManagementPayload> CODEC = StreamCodec.of(
            (buf, val) -> {
                ByteBufCodecs.VAR_INT.encode(buf, val.mode());
                BlockPos.STREAM_CODEC.encode(buf, val.hutPos());
                ByteBufCodecs.STRING_UTF8.encode(buf, val.colonyName());
                COLONIST_LIST.encode(buf, val.colonists());
                ZONE_LIST.encode(buf, val.zones());
                REQUEST_LIST.encode(buf, val.requests());
                DEATH_LIST.encode(buf, val.deaths());
                ByteBufCodecs.VAR_INT.encode(buf, val.postboxCount());
                STRING_LIST.encode(buf, val.availableJobIds());
            },
            buf -> new OpenManagementPayload(
                    ByteBufCodecs.VAR_INT.decode(buf),
                    BlockPos.STREAM_CODEC.decode(buf),
                    ByteBufCodecs.STRING_UTF8.decode(buf),
                    new ArrayList<>(COLONIST_LIST.decode(buf)),
                    new ArrayList<>(ZONE_LIST.decode(buf)),
                    new ArrayList<>(REQUEST_LIST.decode(buf)),
                    new ArrayList<>(DEATH_LIST.decode(buf)),
                    ByteBufCodecs.VAR_INT.decode(buf),
                    new ArrayList<>(STRING_LIST.decode(buf))
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
