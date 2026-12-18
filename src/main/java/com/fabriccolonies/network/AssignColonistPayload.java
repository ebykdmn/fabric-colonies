package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.UUID;

public record AssignColonistPayload(
        BlockPos hutPos,
        int opType,
        int returnMode,
        UUID colonistUuid,
        UUID targetUuid,
        int zoneId
) {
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

    public static final Identifier CHANNEL_ID = new Identifier(FabricColoniesMod.MOD_ID, "assign_colonist");

    public PacketByteBuf toBuf() {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeBlockPos(hutPos);
        buf.writeVarInt(opType);
        buf.writeVarInt(returnMode);
        buf.writeUuid(colonistUuid);
        buf.writeUuid(targetUuid);
        buf.writeVarInt(zoneId);
        return buf;
    }

    public static AssignColonistPayload read(PacketByteBuf buf) {
        return new AssignColonistPayload(
                buf.readBlockPos(),
                buf.readVarInt(),
                buf.readVarInt(),
                buf.readUuid(),
                buf.readUuid(),
                buf.readVarInt()
        );
    }
}
