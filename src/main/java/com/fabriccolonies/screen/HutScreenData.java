package com.fabriccolonies.screen;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;

public record HutScreenData(BlockPos pos, String hutTypeId, String colonyName, String workerName, String workerStatusKey) {
    public void write(PacketByteBuf buf) {
        buf.writeBlockPos(pos);
        buf.writeString(hutTypeId);
        buf.writeString(colonyName);
        buf.writeString(workerName);
        buf.writeString(workerStatusKey);
    }

    public static HutScreenData read(PacketByteBuf buf) {
        return new HutScreenData(
                buf.readBlockPos(),
                buf.readString(),
                buf.readString(),
                buf.readString(),
                buf.readString()
        );
    }
}
