package com.fabriccolonies.network;

import com.fabriccolonies.FabricColoniesMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record HutActionPayload(BlockPos hutPos, int actionId) implements CustomPacketPayload {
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
    public static final int ACTION_SET_THEME_BASE = 20;

    public static final CustomPacketPayload.Type<HutActionPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(FabricColoniesMod.MOD_ID, "hut_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HutActionPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, HutActionPayload::hutPos,
            ByteBufCodecs.VAR_INT, HutActionPayload::actionId,
            HutActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
