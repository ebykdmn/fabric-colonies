package com.fabriccolonies.screen;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.math.BlockPos;

public record HutScreenData(BlockPos pos, String hutTypeId, String colonyName, String workerName, String workerStatusKey) {
    public static final PacketCodec<RegistryByteBuf, HutScreenData> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, HutScreenData::pos,
            PacketCodecs.STRING, HutScreenData::hutTypeId,
            PacketCodecs.STRING, HutScreenData::colonyName,
            PacketCodecs.STRING, HutScreenData::workerName,
            PacketCodecs.STRING, HutScreenData::workerStatusKey,
            HutScreenData::new
    );
}
