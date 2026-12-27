package com.goodcontent.oredeposits.ore;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.goodcontent.oredeposits.RealisticOresMod;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraftforge.fml.ModList;

public final class OreDefinitionLoader {
    private static final Gson GSON = new Gson();

    private OreDefinitionLoader() {
    }

    public static List<OreDefinition> loadAll() {
        return loadAll(modDataDirectory("ore_deposits"));
    }

    static List<OreDefinition> loadAll(Path directory) {
        List<Path> files = jsonFiles(directory);
        if (files.isEmpty()) throw new IllegalStateException("No ore definitions found in " + directory);
        Map<String, String> owners = new LinkedHashMap<>();
        owners.put("oil_seep", "the built-in oil seep");
        return files.stream().map(path -> {
            OreDefinition definition = readJson(path, OreDefinition.class);
            try {
                definition.validate();
                for (String host : List.of("stone", "deepslate")) {
                    if (definition.variantByHost(host).isEmpty()) {
                        throw new IllegalArgumentException("Ore " + definition.id() + " needs a " + host + " variant for native placement");
                    }
                }
                for (OreDefinition.VariantDefinition variant : definition.variants()) {
                    checkBlockId(owners, variant.blockId(), path + " (" + variant.host() + ")");
                }
                checkBlockId(owners, "core_" + definition.id(), path + " (core)");
                checkBlockId(owners, definition.surfaceSampleBlockId(), path + " (surface sample)");
            } catch (IllegalArgumentException | NullPointerException error) {
                throw new IllegalArgumentException("Invalid ore definition " + path + ": " + error.getMessage(), error);
            }
            return definition;
        }).toList();
    }

    private static void checkBlockId(Map<String, String> owners, String id, String owner) {
        if (!id.matches("[a-z0-9/._-]+")) throw new IllegalArgumentException("Invalid block ID " + id + " in " + owner);
        String existing = owners.putIfAbsent(id, owner);
        if (existing != null) throw new IllegalArgumentException("Block ID " + id + " is used by " + existing + " and " + owner);
    }

    static <T> List<T> loadDirectory(String directoryName, Class<T> type) {
        return jsonFiles(modDataDirectory(directoryName)).stream().map(path -> readJson(path, type)).toList();
    }

    private static List<Path> jsonFiles(Path directory) {
        try (var stream = Files.list(directory)) {
            return stream.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString())).toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to load JSON directory " + directory, exception);
        }
    }

    private static <T> T readJson(Path path, Class<T> type) {
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            T parsed = GSON.fromJson(reader, type);
            if (parsed == null) {
                throw new IllegalStateException("Parsed null JSON object from " + path);
            }
            return parsed;
        } catch (IOException | JsonParseException exception) {
            throw new IllegalStateException("Failed to read " + path, exception);
        }
    }

    static Path modDataDirectory(String directoryName) {
        var modFile = ModList.get().getModFileById(RealisticOresMod.MOD_ID);
        if (modFile == null) {
            throw new IllegalStateException("Mod file not found for " + RealisticOresMod.MOD_ID);
        }

        Path directory = modFile.getFile().findResource("data", RealisticOresMod.MOD_ID, directoryName);
        if (!Files.exists(directory)) {
            throw new IllegalStateException("Missing resource directory " + directory);
        }
        return directory;
    }
}
