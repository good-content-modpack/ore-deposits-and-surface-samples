package com.goodcontent.oredeposits.compat;

import com.goodcontent.oredeposits.RealisticOresMod;
import com.goodcontent.oredeposits.block.GeologicalOreBlock;
import com.goodcontent.oredeposits.registry.ModBlocks;
import dev.lukebemish.excavatedvariants.impl.ModifiedOreBlock;
import dev.lukebemish.excavatedvariants.impl.recipe.OreConversionRecipe;
import java.util.Set;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Optional typed bridge guarded by the loaded mod and its declared compatible version. */
public final class ExcavatedVariantSupport {
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile Index indexes;
    private record Key<T>(String family, T host) {}
    private record Index(UniqueIndex<Key<Block>, Variant> blocks, UniqueIndex<Key<Item>, Variant> items) {}

    private ExcavatedVariantSupport() {
    }

    /** EV 3.0.9's one-slot conversion competes with separation and silently trades
     * any host for stone. Exclude our margins only, before the first recipe lookup. */
    public static void reserveMarginRecipes() {
        if (!ModList.get().isLoaded("excavated_variants")) return;
        OreConversionRecipe.oreMap.values().removeIf(target -> nativeOre(target) != null);
        if (OreConversionRecipe.itemMap != null) {
            OreConversionRecipe.itemMap.keySet().removeIf(item -> rawItemVariant(item) != null);
        }
    }

    public static @Nullable Variant identify(Item item) {
        Variant candidate = rawItemVariant(item);
        if (candidate == null || candidate.substrate().asItem() == Items.AIR) return null;
        Variant unique = find(candidate.family(), candidate.substrate().asItem());
        return candidate.equals(unique) ? candidate : null;
    }

    private static @Nullable Variant rawItemVariant(Item item) {
        return item instanceof BlockItem blockItem && blockItem.getBlock().asItem() == item
                ? identifyBlock(blockItem.getBlock()) : null;
    }

    /** Safe during block registration, when the matching BlockItem may not exist yet. */
    public static @Nullable Variant identifyBlock(@Nullable Block block) {
        if (!ModList.get().isLoaded("excavated_variants")) return null;
        if (!(block instanceof ModifiedOreBlock modifiedOre)) {
            return null;
        }
        String family = modifiedOre.ore.id;
        ResourceLocation substrateId = modifiedOre.stone.blockId;
        boolean known = ModBlocks.oreDefinitions().stream().anyMatch(definition -> definition.id().equals(family));
        if (!known || modifiedOre.ore.blockId.stream().map(ExcavatedVariantSupport::nativeOre)
                .noneMatch(nativeOre -> nativeOre != null && nativeOre.family().equals(family))) {
            if (!known && modifiedOre.ore.blockId.stream().anyMatch(id -> id.getNamespace().equals(RealisticOresMod.MOD_ID))) {
                warnOnce(block, "unknown deposit family " + family);
            }
            return null;
        }
        Block substrate = substrateId != null && ForgeRegistries.BLOCKS.containsKey(substrateId)
                ? ForgeRegistries.BLOCKS.getValue(substrateId) : null;
        if (substrate == null || substrate.defaultBlockState().isAir()) {
            warnOnce(block, "unknown substrate " + substrateId);
            return null;
        }
        return new Variant(family, substrate, block);
    }

    public static @Nullable Variant find(String family, Block substrate) {
        return ModList.get().isLoaded("excavated_variants") ? index().blocks.get(new Key<>(family, substrate)) : null;
    }

    public static @Nullable Variant find(String family, Item substrate) {
        return substrate != Items.AIR && ModList.get().isLoaded("excavated_variants")
                ? index().items.get(new Key<>(family, substrate)) : null;
    }

    private static Index index() {
        var ready = indexes;
        if (ready != null) return ready;
        synchronized (ExcavatedVariantSupport.class) {
            if (indexes != null) return indexes;
            var blocks = new UniqueIndex<Key<Block>, Variant>();
            var items = new UniqueIndex<Key<Item>, Variant>();
            for (Block block : ForgeRegistries.BLOCKS.getValues()) {
                Variant variant = identifyBlock(block);
                if (variant == null) continue;
                blocks.add(new Key<>(variant.family(), variant.substrate()), variant);
                Item hostItem = variant.substrate().asItem();
                if (hostItem != Items.AIR && block.asItem() != Items.AIR) items.add(new Key<>(variant.family(), hostItem), variant);
            }
            return indexes = new Index(blocks, items);
        }
    }

    static final class UniqueIndex<K,V> {
        private final Map<K,V> values = new HashMap<>();
        private final Set<K> ambiguous = new HashSet<>();
        void add(K key, V value) {
            if (ambiguous.contains(key)) return;
            var previous = values.putIfAbsent(key, value);
            if (previous != null && !previous.equals(value)) {
                values.remove(key);
                ambiguous.add(key);
            }
        }
        @Nullable V get(K key) { return values.get(key); }
    }

    private static @Nullable GeologicalOreBlock nativeOre(ResourceLocation id) {
        if (id == null || !id.getNamespace().equals(RealisticOresMod.MOD_ID) || !ForgeRegistries.BLOCKS.containsKey(id)) return null;
        return ForgeRegistries.BLOCKS.getValue(id) instanceof GeologicalOreBlock ore && !ore.isCore() ? ore : null;
    }

    private static void warnOnce(Block block, String reason) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        String key = id + ":" + reason;
        if (WARNED.add(key)) {
            RealisticOresMod.LOGGER.warn("Skipping Excavated Variants ore {}: {}", id, reason);
        }
    }

    public record Variant(String family, Block substrate, Block hostedOre) {
    }
}
