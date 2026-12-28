package com.goodcontent.oredeposits.worldgen;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeologicalOreConfigurationTest {
    @Test void mixedHostedFamiliesAndHostedVanillaMixesAreRejectedInEitherOrder() {
        var a = "tin_quartz";
        var b = "copper_bloom";
        java.util.function.Function<String, String> family = output -> "vanilla".equals(output) ? null : output;
        assertEquals(a, HostedTargetRules.family(java.util.List.of(a, a), family));
        assertNull(HostedTargetRules.family(java.util.List.of("vanilla", "vanilla"), family));
        for (var invalid : java.util.List.of(java.util.List.of(a, b), java.util.List.of(b, a),
                java.util.List.of(a, "vanilla"), java.util.List.of("vanilla", a))) {
            assertThrows(IllegalArgumentException.class, () -> HostedTargetRules.family(invalid, family));
        }
    }

    @Test void alternateSubstratesRequireBothDeterministicHostsRegardlessOfOrder() {
        var stone = HostedTargetRules.Host.STONE;
        var deep = HostedTargetRules.Host.DEEPSLATE;
        var other = HostedTargetRules.Host.OTHER;
        assertTrue(HostedTargetRules.admitsAlternates("tin_quartz", java.util.List.of(stone, deep)));
        assertTrue(HostedTargetRules.admitsAlternates("tin_quartz", java.util.List.of(deep, stone)));
        assertFalse(HostedTargetRules.admitsAlternates("tin_quartz", java.util.List.of(stone, other)));
        assertFalse(HostedTargetRules.admitsAlternates("tin_quartz", java.util.List.of(other, other)));
        assertTrue(HostedTargetRules.admitsAlternates("embercrown", java.util.List.of(other, deep, stone)));
    }

    @Test void directBudgetsCannotWrapAnEndpoint() {
        assertThrows(IllegalArgumentException.class, () -> new DepositBudget(Integer.MAX_VALUE, 1));
        assertThrows(IllegalArgumentException.class, () -> new DepositBudget(Integer.MIN_VALUE, Integer.MAX_VALUE));
        assertEquals(66, new DepositBudget(66, 62).target());
    }

    @Test void samplingContextSnapshotsMutableCursor() {
        var cursor = new net.minecraft.core.BlockPos.MutableBlockPos(5, -7, 11);
        var context = new DepositSampleContext(123, cursor, 456, 30, DepositClass.HOME);
        cursor.set(6, 7, 9);
        assertEquals(new net.minecraft.core.BlockPos(5, -7, 11), context.origin());
    }

    @Test void missingTargetsAndInvalidCombinedBudgetProduceCodecErrors() {
        // Exercise the shipping configuration codec with an isolated token standing in for its registry-backed target.
        var codec = GeologicalOreInput.codec(Codec.STRING);
        var data = JsonParser.parseString("""
                {"targets":[],"morphology":"steep_quartz_lode","block_budget":4,"budget_spread":1}
                """).getAsJsonObject();
        var empty = codec.parse(JsonOps.INSTANCE, data);
        assertTrue(empty.error().orElseThrow().message().contains("targets must not be empty"));
        data.add("targets", JsonParser.parseString("[\"minecraft:iron_ore\"]"));
        var invalid = codec.parse(JsonOps.INSTANCE, data);
        assertTrue(invalid.error().orElseThrow().message().contains("block_budget ± budget_spread"));
        data.addProperty("block_budget", 5);
        assertEquals(5, codec.parse(JsonOps.INSTANCE, data).result().orElseThrow().budget());
    }
}
