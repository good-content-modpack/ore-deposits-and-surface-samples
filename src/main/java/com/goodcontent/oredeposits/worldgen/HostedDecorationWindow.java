package com.goodcontent.oredeposits.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;

/** Bounds native decoration reads/writes without discarding an otherwise eligible wide occurrence. */
record HostedDecorationWindow(int minX, int maxX, int minZ, int maxZ) {
    HostedDecorationWindow(ChunkPos center) {
        this(center.getMinBlockX() - 16, center.getMaxBlockX() + 16,
             center.getMinBlockZ() - 16, center.getMaxBlockZ() + 16);
    }

    boolean contains(BlockPos pos) {
        return pos.getX() >= minX && pos.getX() <= maxX && pos.getZ() >= minZ && pos.getZ() <= maxZ;
    }

    BlockPos anchor(BlockPos origin, List<BlockPos> offsets) {
        int lowX = 0, highX = 0, lowZ = 0, highZ = 0;
        for (var offset : offsets) {
            lowX = Math.min(lowX, offset.getX()); highX = Math.max(highX, offset.getX());
            lowZ = Math.min(lowZ, offset.getZ()); highZ = Math.max(highZ, offset.getZ());
        }
        return new BlockPos(fit(origin.getX(), minX - lowX, maxX - highX), origin.getY(),
                fit(origin.getZ(), minZ - lowZ, maxZ - highZ));
    }

    private static int fit(int coordinate, int minAnchor, int maxAnchor) {
        // When the full shape cannot fit on this axis, keep its original origin and
        // let placement clip only the excess cells. Other axes can still fit normally.
        return minAnchor <= maxAnchor ? Math.max(minAnchor, Math.min(maxAnchor, coordinate)) : coordinate;
    }
}
