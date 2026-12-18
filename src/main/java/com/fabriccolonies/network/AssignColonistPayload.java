package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockPos;

import java.util.UUID;

/**
 * C2S payload for assigning individual Guards to Patrol / protect specific workers,
 * assigning Miners & Lumberjacks to numbered Zones (#1, #2...), or clearing resolved requests.
 */
public record AssignColonistPayload(
        BlockPos hutPos,
        int opType,
        int returnMode,
        UUID colonistUuid,
        UUID targetUuid,
        int zoneId
) implements CustomPayload {
    public static final int OP_SET_GUARD_TARGET = 1;
    public static final int OP_SET_WORKER_ZONE = 2;
    public static final int OP_CLEAR_RESOLVED_REQUESTS = 3;
    public static final int OP_TOGGLE_WORK_SOLO = 4;
    public static final int OP_DELETE_ZONE = 5;
    public static final int OP_CLEAR_DEATH_RECORDS = 6;
    public static final int OP_RECALL_CITIZEN = 7;
    /** zoneId carries ColonistJob.ordinal() */
    public static final int OP_CHANGE_JOB = 8;
    public static final int OP_CYCLE_MINE_MODE = 9;
    public static final int OP_MINE_DEPTH_MINUS = 10;
    public static final int OP_MINE_DEPTH_PLUS = 11;
    /** 20..27: speciesIdx = (op - 20) / 2 (0=Cow,1=Sheep,2=Pig,3=Chicken); even = -1, odd = +1 */
    public static final int OP_PASTURE_KEEP_BASE = 20;

    public static final CustomPayload.Id<AssignColonistPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FabricColoniesMod.MOD_ID, "assign_colonist"));

    public static final PacketCodec<RegistryByteBuf, AssignColonistPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, AssignColonistPayload::hutPos,
            PacketCodecs.VAR_INT, AssignColonistPayload::opType,
            PacketCodecs.VAR_INT, AssignColonistPayload::returnMode,
            Uuids.PACKET_CODEC, AssignColonistPayload::colonistUuid,
            Uuids.PACKET_CODEC, AssignColonistPayload::targetUuid,
            PacketCodecs.VAR_INT, AssignColonistPayload::zoneId,
            AssignColonistPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
