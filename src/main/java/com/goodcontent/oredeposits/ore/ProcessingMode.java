package com.goodcontent.oredeposits.ore;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraftforge.registries.ForgeRegistries;

/** Read the recipe pack's recovery witnesses and active outputs, never item presence alone. */
public final class ProcessingMode {
    record Product(ResourceLocation recipe, Set<String> outputs) {}
    private static final List<Product> REQUIRED = new ArrayList<>();
    private static final List<ResourceLocation> LEGACY = new ArrayList<>();

    static {
        family("coal_measures", "minecraft:coal");
        family("copper_bloom", "tconstruct:copper_nugget");
        family("tin_quartz", "fallout_wastelands_:tinnugget");
        family("brassroot", "create:zinc_nugget");
        family("highland_skarn", "kubejs:tungsten_nugget");
        family("ghostpitch", "fallout_wastelands_:uranium_nugget", "fission_reactors:uranium_nugget");
        family("embercrown", "kubejs:thorium_nugget", "fission_reactors:thorium_nugget");
        family("black_shale", "minecraft:redstone");
        REQUIRED.add(new Product(new ResourceLocation("kubejs", "geology/recover/tungsten"), Set.of("kubejs:tungsten_nugget")));
    }

    private ProcessingMode() {}

    private static void family(String family, String... outputs) {
        REQUIRED.add(new Product(new ResourceLocation("kubejs", "geology/recover/" + family), Set.of("ore_deposits:crushed_" + family)));
        for (String mesh : List.of("string", "andesite", "zinc", "brass")) {
            for (String wetness : List.of("dry", "wet")) {
                REQUIRED.add(new Product(new ResourceLocation("ore_deposits", "compat/createsifter/sifting/" + family + "/" + mesh + "_" + wetness), Set.of(outputs)));
            }
        }
        for (String route : List.of("create/rinsing", "pneumaticcraft/separation", "bloodmagic/separation",
                family.equals("tin_quartz") ? "hexerei/diamond_assay" : "hexerei/separation")) {
            LEGACY.add(new ResourceLocation("ore_deposits", "compat/" + route + "/" + family));
        }
    }

    static boolean usesPackNuggets(Function<ResourceLocation, String> output, Predicate<ResourceLocation> present) {
        // Test an explicit pack-owned recovery recipe first: standalone needs only one lookup.
        for (var required : REQUIRED) {
            String result = output.apply(required.recipe());
            if (result == null || !required.outputs().contains(result)) return false;
        }
        return LEGACY.stream().noneMatch(present);
    }

    public static boolean usesPackNuggets(RecipeManager recipes, RegistryAccess registries) {
        return usesPackNuggets(id -> recipes.byKey(id).map(recipe -> recipe.getResultItem(registries))
                        .filter(stack -> !stack.isEmpty()).map(stack -> ForgeRegistries.ITEMS.getKey(stack.getItem()))
                        .map(ResourceLocation::toString).orElse(null),
                id -> recipes.byKey(id).isPresent());
    }
}
