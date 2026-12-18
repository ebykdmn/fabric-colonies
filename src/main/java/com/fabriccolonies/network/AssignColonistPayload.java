package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.UUID;

public record AssignColonistPayload(
        BlockPos hutPos,
        int opType,
        int returnMode,
        UUID colonistUuid,
        UUID targetUuid,
        int zoneId
) implements CustomPacketPayload {
    public static final int OP_SET_GUARD_TARGET = 1;
    public static final int OP_SET_WORKER_ZONE = 2;
    public static final int OP_CLEAR_RESOLVED_REQUESTS = 3;
    public static final int OP_TOGGLE_WORK_SOLO = 4;
    public static final int OP_DELETE_ZONE = 5;
    public static final int OP_CLEAR_DEATH_RECORDS = 6;
    public static final int OP_RECALL_CITIZEN = 7;
    public static final int OP_CHANGE_JOB = 8;
    public static final int OP_CYCLE_MINE_MODE = 9;
    public static final int OP_MINE_DEPTH_MINUS = 10;
    public static final int OP_MINE_DEPTH_PLUS = 11;
    public static final int OP_PASTURE_KEEP_BASE = 20;

    public static final CustomPacketPayload.Type<AssignColonistPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "assign_colonist"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AssignColonistPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, AssignColonistPayload::hutPos,
            ByteBufCodecs.VAR_INT, AssignColonistPayload::opType,
            ByteBufCodecs.VAR_INT, AssignColonistPayload::returnMode,
            UUIDUtil.STREAM_CODEC, AssignColonistPayload::colonistUuid,
            UUIDUtil.STREAM_CODEC, AssignColonistPayload::targetUuid,
            ByteBufCodecs.VAR_INT, AssignColonistPayload::zoneId,
            AssignColonistPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
