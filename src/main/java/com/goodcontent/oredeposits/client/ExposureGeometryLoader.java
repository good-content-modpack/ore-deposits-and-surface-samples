package com.goodcontent.oredeposits.client;

import com.goodcontent.oredeposits.visual.ExposureField;
import com.goodcontent.oredeposits.visual.ExposureState;
import com.google.gson.*;
import java.util.*;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.*;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.model.ElementsModel;
import net.minecraftforge.client.model.geometry.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Same geometry contract for canonical hosts and EV's generated host composites. */
@Mod.EventBusSubscriber(modid = "ore_deposits", bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ExposureGeometryLoader implements IGeometryLoader<ExposureGeometryLoader.Geometry>, ResourceManagerReloadListener {
    public static final ExposureGeometryLoader INSTANCE = new ExposureGeometryLoader();
    private final Map<BakeKey, BakedModel> baked = new HashMap<>();
    private record FaceSlots(String name, List<Material> materials) {}
    private record BakeKey(String geometry, TextureAtlasSprite atlasEpoch, List<BlockElement> elements,
                           List<Map<Direction, FaceSlots>> bindings, Material particle, ItemOverrides overrides) {}


    @SubscribeEvent public static void loaders(ModelEvent.RegisterGeometryLoaders event) { event.register("exposure", INSTANCE); }
    @SubscribeEvent public static void reloaders(RegisterClientReloadListenersEvent event) { event.registerReloadListener(INSTANCE); }
    @Override public synchronized void onResourceManagerReload(ResourceManager manager) {
        baked.clear();

    }
    @Override public Geometry read(JsonObject json, JsonDeserializationContext parser) {
        String family = json.get("family").getAsString();
        if (!ExposureField.FAMILIES.contains(family)) throw new JsonParseException("Unknown exposure family " + family);
        // EV emits parent-only models (for example minecraft:block/cube_all). Resolve
        // them through the same bakery as vanilla rather than inventing host geometry.
        JsonObject vanilla = json.deepCopy();
        vanilla.remove("loader");
        BlockModel base = parser.deserialize(vanilla, BlockModel.class);
        JsonObject slots = new JsonObject();
        for (var entry : json.getAsJsonObject("textures").entrySet())
            if (entry.getKey().startsWith("slot")) slots.add(entry.getKey(), entry.getValue());
        return new Geometry(family, base, slots.toString());
    }

    public record Geometry(String family, BlockModel base, String textureKey) implements IUnbakedGeometry<Geometry> {
        @Override public void resolveParents(Function<ResourceLocation, UnbakedModel> models, IGeometryBakingContext context) {
            base.resolveParents(models);
        }
        @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides, ResourceLocation location) {
            List<BlockElement> elements = base.getElements();
            Set<String> slotNames = new LinkedHashSet<>();
            JsonParser.parseString(textureKey).getAsJsonObject().keySet().stream()
                    .filter(name -> name.startsWith("slot0_")).forEach(name -> slotNames.add(name.substring(6)));
            boolean grassy = slotNames.containsAll(List.of("mineral", "overlay", "top"));
            validateLayout(elements, grassy, location);
            List<Map<Direction, FaceSlots>> bindings = new ArrayList<>();
            for (BlockElement element : elements) {
                var layer = new EnumMap<Direction, FaceSlots>(Direction.class);
                element.faces.forEach((direction, face) -> {
                    String name = slotName(base, face.texture, slotNames, location);
                    List<Material> materials = requiredSlots(name, context::getMaterial, location);
                    layer.put(direction, new FaceSlots(name, materials));
                });
                bindings.add(Map.copyOf(layer));
            }
            // Reload listeners may apply after ModelManager. Use an actual atlas sprite as
            // the epoch and resolved material bindings (including inherited aliases) as identity.
            var epoch = sprites.apply(bindings.get(0).get(Direction.UP).materials().get(0));
            BakeKey key = new BakeKey(family + textureKey + state.getRotation() + state.isUvLocked() + context.getRootTransform()
                    + context.getRenderTypeHint() + context.useAmbientOcclusion() + context.getTransforms().hashCode(), epoch,
                    elements, List.copyOf(bindings), context.getMaterial("particle"), overrides);
            synchronized (INSTANCE) {
                BakedModel existing = INSTANCE.baked.get(key);
                if (existing != null) return existing;
                BakedModel[] variants = new BakedModel[3];
                BakedModel[] turf = grassy ? new BakedModel[3] : null;
                for (int slot = 0; slot < variants.length; slot++) {
                    List<BlockElement> copies = new ArrayList<>();
                    for (int i = 0; i < elements.size(); i++) {
                        BlockElement element = elements.get(i);
                        Map<Direction, BlockElementFace> faces = new EnumMap<>(Direction.class);
                        for (var entry : element.faces.entrySet()) {
                            var face = entry.getValue();
                            String name = bindings.get(i).get(entry.getKey()).name();
                            faces.put(entry.getKey(), new BlockElementFace(face.cullForDirection, face.tintIndex,
                                    "#slot" + slot + "_" + name, face.uv, face.getFaceData()));
                        }
                        copies.add(new BlockElement(element.from, element.to, faces, element.rotation, element.shade, element.getFaceData()));
                    }
                    variants[slot] = new ElementsModel(copies).bake(context, baker, sprites, state, overrides, location);
                    if (turf != null) {
                        // grassy_margin: replace the base and skirt with one tinted side, then draw the original mineral.
                        BlockElement skirt = copies.get(1);
                        Map<Direction, BlockElementFace> faces = new EnumMap<>(Direction.class);
                        skirt.faces.forEach((dir, face) -> faces.put(dir, new BlockElementFace(face.cullForDirection,
                                face.tintIndex, hostTop(copies), face.uv, face.getFaceData())));
                        var grass = new BlockElement(skirt.from, skirt.to, faces, skirt.rotation, skirt.shade, skirt.getFaceData());
                        turf[slot] = new ElementsModel(List.of(grass, copies.get(2))).bake(context, baker, sprites, state, overrides, location);
                    }
                }
                BakedModel result = new ExposureBakedModel(variants, turf);
                INSTANCE.baked.put(key, result);
                return result;
            }
        }

        private static String hostTop(List<BlockElement> layers) {
            return layers.get(0).faces.get(Direction.UP).texture;
        }

        private static String slotName(BlockModel base, String texture, Set<String> slots, ResourceLocation location) {
            String name = texture.startsWith("#") ? texture.substring(1) : texture;
            if (slots.contains(name)) return name;
            // cube_bottom_top inherits cube's #north/#down faces via #side/#bottom
            // aliases. Resolve those aliases BEFORE prefixing the exposure slot.
            Material resolved = base.getMaterial(texture);
            for (String candidate : slots)
                if (base.getMaterial("#" + candidate).equals(resolved)) return candidate;
            throw new JsonParseException(location + ": no exposure slot0 binding for inherited face " + texture);
        }
    }

    static List<Material> requiredSlots(String name, Function<String, Material> materials, ResourceLocation location) {
        List<Material> result = new ArrayList<>(3);
        for (int slot = 0; slot < 3; slot++) {
            String key = "#slot" + slot + "_" + name;
            Material resolved = materials.apply(key);
            if (resolved == null || resolved.texture().equals(MissingTextureAtlasSprite.getLocation()))
                throw new JsonParseException(location + ": missing exposure texture binding " + key);
            result.add(resolved);
        }
        return List.copyOf(result);
    }

    static void validateLayout(List<BlockElement> elements, boolean grassy, ResourceLocation location) {
        if (elements.isEmpty() || grassy && elements.size() != 3)
            throw new JsonParseException(location + ": exposure requires host geometry; turf requires base, skirt, and mineral in order");
        // Ordinary layered hosts (such as SubWild molten stone) keep all their full cubes in order.
        Set<Direction> sides = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
        for (int i = 0; i < elements.size(); i++) {
            BlockElement layer = elements.get(i);
            boolean shape = layer.from.equals(new org.joml.Vector3f(0, 0, 0))
                    && layer.to.equals(new org.joml.Vector3f(16, 16, 16)) && layer.rotation == null;
            if (grassy && i == 1) {
                shape &= layer.faces.keySet().equals(sides) && layer.faces.values().stream()
                        .allMatch(face -> face.tintIndex == 0 && face.texture.equals("#overlay"));
            } else {
                shape &= layer.faces.keySet().equals(EnumSet.allOf(Direction.class));
            }
            if (shape && grassy && i == 0) {
                var top = layer.faces.get(Direction.UP);
                shape = top.tintIndex == 0 && top.texture.equals("#top")
                        && layer.faces.get(Direction.DOWN).texture.equals("#bottom")
                        && sides.stream().allMatch(side -> layer.faces.get(side).texture.equals("#side"));
            } else if (shape && grassy && i == 2) {
                shape = layer.faces.values().stream().allMatch(face -> face.tintIndex == -1 && face.texture.equals("#mineral"));
            }
            if (!shape) throw new JsonParseException(location + ": invalid exposure host layer layout at index " + i);
        }
    }
}
