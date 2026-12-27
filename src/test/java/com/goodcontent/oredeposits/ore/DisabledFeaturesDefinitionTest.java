package com.goodcontent.oredeposits.ore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

final class DisabledFeaturesDefinitionTest {
    private static final Gson GSON = new Gson();

    @Test
    void supportsAlternateSerializedFieldNames() {
        DisabledFeaturesDefinition definition = GSON.fromJson("""
                {
                  "biome_filter": "#minecraft:is_nether",
                  "generation_steps": ["underground_ores", "underground_decoration"],
                  "features": ["ore_deposits:lead_zinc_vein_stone"]
                }
                """, DisabledFeaturesDefinition.class);

        definition.validate();

        assertEquals("#minecraft:is_nether", definition.biomes());
        assertEquals(2, definition.steps().size());
        assertEquals("ore_deposits:lead_zinc_vein_stone", definition.features().get(0));
    }

    @Test
    void enabledDefaultsToTrueWhenFieldIsOmittedOrNull() {
        DisabledFeaturesDefinition omitted = GSON.fromJson("""
                {
                  "features": ["ore_deposits:lead_zinc_vein_stone"]
                }
                """, DisabledFeaturesDefinition.class);
        DisabledFeaturesDefinition explicitNull = GSON.fromJson("""
                {
                  "features": ["ore_deposits:lead_zinc_vein_stone"],
                  "enabled": null
                }
                """, DisabledFeaturesDefinition.class);

        assertTrue(omitted.enabled());
        assertTrue(explicitNull.enabled());
    }

    @Test
    void disabledFlagCanTurnEntryOff() {
        DisabledFeaturesDefinition definition = GSON.fromJson("""
                {
                  "features": ["ore_deposits:lead_zinc_vein_stone"],
                  "enabled": false
                }
                """, DisabledFeaturesDefinition.class);

        assertFalse(definition.enabled());
    }

    @Test
    void validationRejectsMissingFeatures() {
        DisabledFeaturesDefinition definition = GSON.fromJson("""
                {
                  "features": []
                }
                """, DisabledFeaturesDefinition.class);

        assertThrows(IllegalArgumentException.class, definition::validate);
    }

    @Test
    void validationRejectsBlankBiomeFilter() {
        DisabledFeaturesDefinition definition = GSON.fromJson("""
                {
                  "biomes": " ",
                  "features": ["ore_deposits:lead_zinc_vein_stone"]
                }
                """, DisabledFeaturesDefinition.class);

        assertThrows(IllegalArgumentException.class, definition::validate);
    }

    @Test
    void validationIdentifiesInvalidElementsBeforeCompilingRules() {
        for (String field : new String[] { "steps", "features" }) {
            for (String invalid : new String[] { "null", "\" \"" }) {
                var json = com.google.gson.JsonParser.parseString("""
                        {"steps":["underground_ores"],"features":["minecraft:ore_diamond"]}
                        """).getAsJsonObject();
                json.getAsJsonArray(field).add(com.google.gson.JsonParser.parseString(invalid));
                var definition = GSON.fromJson(json, DisabledFeaturesDefinition.class);
                var error = assertThrows(IllegalArgumentException.class, definition::validate);
                assertTrue(error.getMessage().contains(field + "[1]"));
            }
        }
    }

    @Test
    void compilesOptionalBiomeSelectorAndRejectsBareOrMalformedTags() {
        for (String value : new String[] { "#", "##minecraft:is_overworld", "#minecraft:", "minecraft:", "#Optional:bad" }) {
            var json = new com.google.gson.JsonObject();
            json.addProperty("biomes", value);
            var definition = GSON.fromJson(json, DisabledFeaturesDefinition.class);
            assertTrue(assertThrows(IllegalArgumentException.class, definition::validate).getMessage().contains("biomes"));
        }
        var tag = GSON.fromJson("""
                {"biomes":"#optional_mod:deep_caves","features":["minecraft:ore_diamond"]}
                """, DisabledFeaturesDefinition.class);
        tag.validate();
        assertTrue(tag.biomeSelector().tag());
        assertEquals("optional_mod:deep_caves", tag.biomeSelector().id().toString());
    }

    @Test
    void validationRejectsMissingGenerationSteps() {
        DisabledFeaturesDefinition definition = GSON.fromJson("""
                {
                  "steps": [],
                  "features": ["ore_deposits:lead_zinc_vein_stone"]
                }
                """, DisabledFeaturesDefinition.class);

        assertThrows(IllegalArgumentException.class, definition::validate);
    }
}
