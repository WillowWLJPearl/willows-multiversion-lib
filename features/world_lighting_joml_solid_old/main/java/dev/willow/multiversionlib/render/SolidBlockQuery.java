package dev.willow.multiversionlib.render;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

final class SolidBlockQuery {
    static boolean opaque(ClientLevel level,BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).isSolidRender(level,pos);
    }
}
