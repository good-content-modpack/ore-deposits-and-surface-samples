package com.goodcontent.oredeposits.ore;

import java.util.Map;

/** Item identities used when an active Java reward bypasses LootJS loot-table modifiers. */
public final class DirectRawMetalRoute {
    private static final Map<String, String> OUTPUTS = Map.of(
            "minecraft:raw_iron", "ore_deposits:small_ore_chunk_tin_quartz",
            "minecraft:raw_copper", "ore_deposits:small_ore_chunk_copper_bloom",
            "minecraft:raw_gold", "minecraft:gold_nugget",
            "minecraft:raw_iron_block", "ore_deposits:ore_chunk_tin_quartz",
            "minecraft:raw_copper_block", "minecraft:copper_block",
            "minecraft:raw_gold_block", "minecraft:gold_block");

    private DirectRawMetalRoute() {
    }

    public static String outputId(String inputId) {
        return OUTPUTS.getOrDefault(inputId, inputId);
    }
}
