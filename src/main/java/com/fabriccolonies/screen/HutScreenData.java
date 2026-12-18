package com.fabriccolonies.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record HutScreenData(BlockPos pos, String hutTypeId, String colonyName, String workerName, String workerStatusKey) {
    public static final StreamCodec<RegistryFriendlyByteBuf, HutScreenData> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, HutScreenData::pos,
            ByteBufCodecs.STRING_UTF8, HutScreenData::hutTypeId,
            ByteBufCodecs.STRING_UTF8, HutScreenData::colonyName,
            ByteBufCodecs.STRING_UTF8, HutScreenData::workerName,
            ByteBufCodecs.STRING_UTF8, HutScreenData::workerStatusKey,
            HutScreenData::new
    );
}
