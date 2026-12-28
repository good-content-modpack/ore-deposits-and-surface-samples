package com.goodcontent.oredeposits.ore;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

final class ProcessedOreResourcesTest {
    private static final Set<String> RETIRED = Set.of("ore_deposits:ironstone", "ore_deposits:core_ironstone",
            "ore_deposits:deepslate_ironstone", "ore_deposits:crushed_ironstone", "ore_deposits:ore_chunk_ironstone",
            "ore_deposits:rinsed_ironstone", "ore_deposits:small_ore_chunk_ironstone");

    @Test void processedTagsPreserveEveryActiveValueAndRemoveOnlyRetiredIds() throws Exception {
        for (String name : List.of("data/forge/tags/blocks/ores.json", "data/minecraft/tags/blocks/mineable/pickaxe.json",
                "data/ore_deposits/tags/blocks/deposit_ore_blocks.json", "data/ore_deposits/tags/items/crushed_feeds.json",
                "data/ore_deposits/tags/items/deposit_chunks.json", "data/ore_deposits/tags/items/rinsed_feeds.json",
                "data/ore_deposits/tags/items/small_ore_chunks.json")) {
            JsonObject expected = source(name);
            JsonArray values = expected.getAsJsonArray("values");
            for (int i = values.size() - 1; i >= 0; i--) {
                JsonElement value = values.get(i);
                if (value.isJsonPrimitive() && (RETIRED.contains(value.getAsString())
                        || value.getAsString().equals("#ore_deposits:deposit_ore_blocks/ironstone"))) values.remove(i);
            }
            assertEquals(expected, processed(name), name);
        }
    }

    @Test void processedLanguageAndEvModifierRetainEveryUnrelatedEntry() throws Exception {
        String language = "assets/ore_deposits/lang/en_us.json";
        JsonObject translations = source(language);
        for (String id : RETIRED) {
            String suffix = id.replace(':', '.');
            translations.remove("item." + suffix);
            translations.remove("block." + suffix);
        }
        translations.remove("block.ore_deposits.surface_sample_ironstone");
        assertEquals(translations, processed(language));
        String modifier = "defaultresources/excavated_variants/excavated_variants/modifiers/non_realistic_ore_item_tags.json5";
        JsonObject expected = source(modifier);
        var rules = expected.getAsJsonObject("filter").getAsJsonObject("filter").getAsJsonArray("filters");
        assertTrue(rules.remove(new com.google.gson.JsonPrimitive("ore:ironstone")));
        assertEquals(expected, processed(modifier));
    }

    private static JsonObject source(String name) throws Exception {
        try (var reader = Files.newBufferedReader(Path.of("src/main/resources").resolve(name))) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static JsonObject processed(String name) throws Exception {
        try (var stream = ProcessedOreResourcesTest.class.getResourceAsStream('/' + name)) {
            assertNotNull(stream, name);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
