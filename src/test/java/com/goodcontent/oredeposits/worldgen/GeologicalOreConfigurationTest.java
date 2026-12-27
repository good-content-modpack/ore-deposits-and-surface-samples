package com.goodcontent.oredeposits.worldgen;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GeologicalOreConfigurationTest {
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
