package com.goodcontent.oredeposits.ore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ProcessingModeTest {
    @Test void registeredOrRecoverableNuggetsAndStandaloneRecipesCannotHideLegacyItems() {
        var recipes = new HashMap<ResourceLocation, String>();
        recipes.put(id("ore_deposits:compat/createsifter/sifting/highland_skarn/andesite_dry"), "ore_deposits:tungsten_concentrate");
        // Even a third-party recovery recipe producing the pack item is not a complete processing-mode witness.
        recipes.put(id("kubejs:geology/recover/tungsten"), "kubejs:tungsten_nugget");
        assertFalse(usesPack(recipes));
        recipes.putAll(pack());
        recipes.put(id("ore_deposits:compat/createsifter/sifting/highland_skarn/andesite_dry"), "ore_deposits:tungsten_concentrate");
        assertFalse(usesPack(recipes));
    }

    @Test void onlyCompleteActiveOverridesEnablePackGuidance() {
        var recipes = pack();
        assertTrue(usesPack(recipes));
        recipes.put(id("ore_deposits:compat/create/rinsing/tin_quartz"), "ore_deposits:rinsed_tin_quartz");
        assertFalse(usesPack(recipes));
        recipes = pack();
        recipes.remove(id("ore_deposits:compat/createsifter/sifting/black_shale/brass_wet"));
        assertFalse(usesPack(recipes));
    }

    private static HashMap<ResourceLocation, String> pack() {
        var recipes = new HashMap<ResourceLocation, String>();
        Map.of("coal_measures", "minecraft:coal", "copper_bloom", "tconstruct:copper_nugget", "tin_quartz", "fallout_wastelands_:tinnugget",
                "brassroot", "create:zinc_nugget", "highland_skarn", "kubejs:tungsten_nugget", "ghostpitch", "fission_reactors:uranium_nugget",
                "embercrown", "kubejs:thorium_nugget", "black_shale", "minecraft:redstone").forEach((family, output) -> {
            recipes.put(id("kubejs:geology/recover/" + family), "ore_deposits:crushed_" + family);
            for (var mesh : List.of("string", "andesite", "zinc", "brass")) {
                for (var variant : List.of("dry", "wet")) {
                    recipes.put(id("ore_deposits:compat/createsifter/sifting/" + family + "/" + mesh + "_" + variant), output);
                }
            }
        });
        recipes.put(id("kubejs:geology/recover/tungsten"), "kubejs:tungsten_nugget");
        return recipes;
    }

    private static boolean usesPack(Map<ResourceLocation, String> recipes) {
        return ProcessingMode.usesPackNuggets(recipes::get, recipes::containsKey);
    }

    private static ResourceLocation id(String id) { return new ResourceLocation(id); }
}
