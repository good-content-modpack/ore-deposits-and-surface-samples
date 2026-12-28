package com.goodcontent.oredeposits.client;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SalienceTooltipIdentityTest {
    @Test void nativeAndAlternateHostBlocksHaveTheSameAssay() {
        var nativeOre = SalienceTooltips.Identity.fromBlock(new ResourceLocation("ore_deposits", "copper_bloom"));
        assertEquals(SalienceTooltips.Identity.COPPER_BLOOM, nativeOre);
        assertSame(nativeOre, SalienceTooltips.Identity.fromBlock(new ResourceLocation("excavated_variants", "andesite_copper_bloom")));
        assertSame(nativeOre, SalienceTooltips.Identity.fromMaterial(new ResourceLocation("ore_deposits", "crushed_copper_bloom")));
        assertNull(SalienceTooltips.Identity.fromMaterial(new ResourceLocation("foreign", "crushed_copper_bloom")));
    }
}
