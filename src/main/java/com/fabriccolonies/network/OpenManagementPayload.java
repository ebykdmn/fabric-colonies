package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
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
) {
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
    ) {}

    public record ZoneEntry(int id, int displayNumber, String kind, BlockPos center, int radius,
                            int keepCows, int keepSheep, int keepPigs, int keepChickens,
                            int mineMode, int mineDepth, boolean mineVertical, String facingName) {}

    public record RequestEntry(int id, String colonistName, String jobId, String requestKey, String detail, boolean resolved) {}

    public record DeathEntry(String colonistName, String jobId, int skillLevel, BlockPos pos, String cause, long worldDay) {}

    public static final Identifier CHANNEL_ID = new Identifier(FabricColoniesMod.MOD_ID, "open_management");

    public PacketByteBuf toBuf() {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(mode);
        buf.writeBlockPos(hutPos);
        buf.writeString(colonyName);

        buf.writeVarInt(colonists.size());
        for (ColonistEntry c : colonists) {
            buf.writeUuid(c.uuid());
            buf.writeString(c.name());
            buf.writeString(c.jobId());
            buf.writeUuid(c.protectTargetUuid());
            buf.writeVarInt(c.assignedZoneId());
            buf.writeBoolean(c.workWithoutGuard());
            buf.writeVarInt(c.skillLevel());
            buf.writeString(c.activityKey());
            buf.writeVarInt(c.hp());
            buf.writeVarInt(c.maxHp());
            buf.writeVarInt(c.hunger());
            buf.writeVarInt(c.bagUsed());
            buf.writeBlockPos(c.pos());
        }

        buf.writeVarInt(zones.size());
        for (ZoneEntry z : zones) {
            buf.writeVarInt(z.id());
            buf.writeVarInt(z.displayNumber());
            buf.writeString(z.kind());
            buf.writeBlockPos(z.center());
            buf.writeVarInt(z.radius());
            buf.writeVarInt(z.keepCows());
            buf.writeVarInt(z.keepSheep());
            buf.writeVarInt(z.keepPigs());
            buf.writeVarInt(z.keepChickens());
            buf.writeVarInt(z.mineMode());
            buf.writeVarInt(z.mineDepth());
            buf.writeBoolean(z.mineVertical());
            buf.writeString(z.facingName());
        }

        buf.writeVarInt(requests.size());
        for (RequestEntry r : requests) {
            buf.writeVarInt(r.id());
            buf.writeString(r.colonistName());
            buf.writeString(r.jobId());
            buf.writeString(r.requestKey());
            buf.writeString(r.detail());
            buf.writeBoolean(r.resolved());
        }

        buf.writeVarInt(deaths.size());
        for (DeathEntry d : deaths) {
            buf.writeString(d.colonistName());
            buf.writeString(d.jobId());
            buf.writeVarInt(d.skillLevel());
            buf.writeBlockPos(d.pos());
            buf.writeString(d.cause());
            buf.writeVarLong(d.worldDay());
        }

        buf.writeVarInt(postboxCount);

        buf.writeVarInt(availableJobIds.size());
        for (String s : availableJobIds) {
            buf.writeString(s);
        }
        return buf;
    }

    public static OpenManagementPayload read(PacketByteBuf buf) {
        int mode = buf.readVarInt();
        BlockPos hutPos = buf.readBlockPos();
        String colonyName = buf.readString();

        int colCount = buf.readVarInt();
        List<ColonistEntry> cols = new ArrayList<>(colCount);
        for (int i = 0; i < colCount; i++) {
            cols.add(new ColonistEntry(
                    buf.readUuid(),
                    buf.readString(),
                    buf.readString(),
                    buf.readUuid(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readString(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBlockPos()
            ));
        }

        int zoneCount = buf.readVarInt();
        List<ZoneEntry> zones = new ArrayList<>(zoneCount);
        for (int i = 0; i < zoneCount; i++) {
            zones.add(new ZoneEntry(
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readString(),
                    buf.readBlockPos(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readString()
            ));
        }

        int reqCount = buf.readVarInt();
        List<RequestEntry> reqs = new ArrayList<>(reqCount);
        for (int i = 0; i < reqCount; i++) {
            reqs.add(new RequestEntry(
                    buf.readVarInt(),
                    buf.readString(),
                    buf.readString(),
                    buf.readString(),
                    buf.readString(),
                    buf.readBoolean()
            ));
        }

        int deathCount = buf.readVarInt();
        List<DeathEntry> deaths = new ArrayList<>(deathCount);
        for (int i = 0; i < deathCount; i++) {
            deaths.add(new DeathEntry(
                    buf.readString(),
                    buf.readString(),
                    buf.readVarInt(),
                    buf.readBlockPos(),
                    buf.readString(),
                    buf.readVarLong()
            ));
        }

        int postboxCount = buf.readVarInt();

        int jobCount = buf.readVarInt();
        List<String> availableJobIds = new ArrayList<>(jobCount);
        for (int i = 0; i < jobCount; i++) {
            availableJobIds.add(buf.readString());
        }

        return new OpenManagementPayload(mode, hutPos, colonyName, cols, zones, reqs, deaths, postboxCount, availableJobIds);
    }
}
