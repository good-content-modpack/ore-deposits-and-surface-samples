package com.goodcontent.oredeposits.ore;

import com.google.gson.annotations.SerializedName;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

public final class DisabledFeaturesDefinition {
    @SerializedName(value = "biomes", alternate = "biome_filter")
    private String biomes = "#minecraft:is_overworld";
    @SerializedName(value = "steps", alternate = "generation_steps")
    private List<String> steps = List.of("underground_ores");
    private List<String> features = List.of();
    private Boolean enabled = Boolean.TRUE;

    public String biomes() {
        return biomes;
    }

    public List<String> steps() {
        return steps;
    }

    public List<String> features() {
        return features;
    }

    public boolean enabled() {
        return enabled == null || enabled;
    }

    public void validate() {
        biomeSelector();
        if (steps == null || steps.isEmpty()) {
            throw new IllegalArgumentException("steps must contain at least one generation step");
        }
        if (features == null || features.isEmpty()) {
            throw new IllegalArgumentException("features must contain at least one placed feature id");
        }
        for (int i = 0; i < steps.size(); i++) require(steps.get(i), "steps[" + i + "]");
        for (int i = 0; i < features.size(); i++) require(features.get(i), "features[" + i + "]");
    }

    public BiomeSelector biomeSelector() {
        require(biomes, "biomes");
        boolean tag = biomes.startsWith("#");
        ResourceLocation location = ResourceLocation.tryParse(tag ? biomes.substring(1) : biomes);
        if (location == null || location.getPath().isEmpty())
            throw new IllegalArgumentException("Invalid biomes selector: " + biomes);
        return new BiomeSelector(location, tag);
    }

    public record BiomeSelector(ResourceLocation id, boolean tag) {}

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required field: " + field);
        }
    }
}
