package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public record HutActionPayload(BlockPos hutPos, int actionId) implements CustomPayload {
    public static final int ACTION_BUILD_OR_UPGRADE = 1;
    public static final int ACTION_RECRUIT_COLONIST = 2;
    public static final int ACTION_TOGGLE_FREE_BUILD = 3;
    public static final int ACTION_RECALL_WORKER = 4;
    public static final int ACTION_CYCLE_THEME = 5;
    public static final int ACTION_TOGGLE_ESCORT = 6;
    public static final int ACTION_OPEN_REQUESTS = 7;
    public static final int ACTION_OPEN_ASSIGNMENTS = 8;
    public static final int ACTION_RECRUIT_FOR_HUT = 9;
    public static final int ACTION_GIVE_MARKER = 10;
    public static final int ACTION_OPEN_STATS = 11;
    public static final int ACTION_GIVE_POSTBOX = 12;
    public static final int ACTION_OPEN_CITIZENS = 13;
    public static final int ACTION_SET_THEME_BASE = 20; // 20 + ColonyTheme.ordinal()

    public static final CustomPayload.Id<HutActionPayload> ID =
            new CustomPayload.Id<>(Identifier.of(FabricColoniesMod.MOD_ID, "hut_action"));

    public static final PacketCodec<RegistryByteBuf, HutActionPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, HutActionPayload::hutPos,
            PacketCodecs.VAR_INT, HutActionPayload::actionId,
            HutActionPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
