package com.goodcontent.oredeposits.ore;

import com.google.gson.Gson;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.GenerationStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

final class OreRegistrationDefinitionsTest {
    @TempDir Path directory;

    @Test void rejectsAnEmptyOreDirectoryBeforeRegistration() {
        assertThrows(IllegalStateException.class, () -> OreDefinitionLoader.loadAll(directory));
    }

    @Test void requiresBothNativeHostsForARegisteredOre() throws IOException {
        for (String supplied : List.of("stone", "deepslate")) {
            write("test", variant(supplied, "test_ore"));
            String missing = supplied.equals("stone") ? "deepslate" : "stone";
            assertTrue(reject().getMessage().contains("needs a " + missing + " variant"));
        }
        write("test", variant("stone", "test_ore") + "," + variant("deepslate", "deepslate_test_ore"));
        assertEquals(1, OreDefinitionLoader.loadAll(directory).size());
    }

    @Test void rejectsDuplicateAndReservedBlockIdsAcrossAllRegistrationPaths() throws IOException {
        write("test", variant("stone", "same") + "," + variant("deepslate", "same"));
        assertTrue(reject().getMessage().contains("Block ID same"));
        write("test", variant("stone", "oil_seep") + "," + variant("deepslate", "second"));
        assertTrue(reject().getMessage().contains("Block ID oil_seep"));
        write("test", variant("stone", "core_test") + "," + variant("deepslate", "second"));
        assertTrue(reject().getMessage().contains("Block ID core_test"));
        write("test", variant("stone", "first") + "," + variant("deepslate", "second"));
        write("other", variant("stone", "surface_sample_test") + "," + variant("deepslate", "third"));
        assertTrue(reject().getMessage().contains("Block ID surface_sample_test"));
        write("other", variant("stone", "first") + "," + variant("deepslate", "third"));
        assertTrue(reject().getMessage().contains("Block ID first"));
    }

    @Test void bundledDefinitionsPassRegistrationAndGenerationStepParsing() throws IOException {
        Path data = Path.of("src/main/resources/data/ore_deposits");
        assertEquals(9, OreDefinitionLoader.loadAll(data.resolve("ore_deposits")).size());
        try (var files = Files.list(data.resolve("disabled_placed_features"))) {
            var rules = files.filter(path -> path.toString().endsWith(".json")).toList();
            assertFalse(rules.isEmpty());
            for (var path : rules) {
                var definition = new Gson().fromJson(Files.readString(path), DisabledFeaturesDefinition.class);
                definition.validate();
                for (String step : definition.steps()) assertNotNull(GenerationStep.Decoration.valueOf(step.toUpperCase(Locale.ROOT)), path.toString());
                for (String feature : definition.features()) assertNotNull(ResourceLocation.tryParse(feature), path.toString());
            }
        }
    }

    private IllegalArgumentException reject() {
        return assertThrows(IllegalArgumentException.class, () -> OreDefinitionLoader.loadAll(directory));
    }

    private void write(String name, String variants) throws IOException {
        Files.writeString(directory.resolve(name + ".json"), """
                {"id":"%s","display_name":"test","variants":[%s]}
                """.formatted(name, variants));
    }

    private static String variant(String host, String block) {
        return """
                {"host":"%s","block_id":"%s","texture_mode":"cube_all",
                "textures":{"all":"ore_deposits:block/example"},"copy_properties_from":"minecraft:%s"}
                """.formatted(host, block, host);
    }
}
