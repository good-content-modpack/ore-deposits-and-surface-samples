package com.goodcontent.oredeposits.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HostedDecorationWindowTest {
    @Test void signedWindowRetainsWholeBodyWhenItCanFit() {
        var window = new HostedDecorationWindow(new ChunkPos(-2, -1));
        var origin = new BlockPos(-46, 9, -4);
        var offsets = List.of(new BlockPos(-7, 1, 0), new BlockPos(0, 1, 9));
        var anchor = window.anchor(origin, offsets);
        assertEquals(new BlockPos(-41, 9, -4), anchor);
        assertTrue(offsets.stream().map(anchor::offset).allMatch(window::contains));
        assertFalse(window.contains(new BlockPos(-49, 9, -4)));
        assertFalse(window.contains(new BlockPos(0, 9, -4)));
    }

    @Test void maxIndustrialSeamKeepsInWindowCellsAcrossStrikes() {
        var origin = new BlockPos(-25, 8, -23);
        var window = new HostedDecorationWindow(new ChunkPos(origin));
        boolean clipped = false;
        for (int strike = 0; strike < 16; strike++) {
            var context = new DepositSampleContext(42, origin, strike, 16384, DepositClass.HOME);
            var offsets = DepositMorphology.BROKEN_STRATIFORM_SEAM.sample(context);
            var anchor = window.anchor(origin, offsets);
            var retained = offsets.stream().map(anchor::offset).filter(window::contains).count();
            assertTrue(retained > 0, "Whole deposit lost at strike seed " + strike);
            clipped |= retained < offsets.size();
        }
        assertTrue(clipped, "This corpus must exercise at least one oversized deposit");
    }
}
