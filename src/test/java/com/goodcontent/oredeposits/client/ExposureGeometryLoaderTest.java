package com.goodcontent.oredeposits.client;

import com.google.gson.JsonParseException;
import net.minecraft.client.renderer.block.model.BlockElement;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class ExposureGeometryLoaderTest {
    private static final ResourceLocation MODEL = new ResourceLocation("test:model");
    private static final ResourceLocation ATLAS = new ResourceLocation("test:atlas");
    private static final EnumSet<Direction> SIDES = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);

    @Test void allUsedSlotMaterialsMustResolveIncludingTheLastSlot() {
        Material side = new Material(ATLAS, new ResourceLocation("test:side"));
        Material missing = new Material(ATLAS, MissingTextureAtlasSprite.getLocation());
        assertEquals(List.of(side, side, side), ExposureGeometryLoader.requiredSlots("north", key -> side, MODEL));
        var failure = assertThrows(JsonParseException.class, () -> ExposureGeometryLoader.requiredSlots("north",
                key -> key.equals("#slot2_north") ? missing : side, MODEL));
        assertTrue(failure.getMessage().contains("test:model"));
        assertTrue(failure.getMessage().contains("#slot2_north"));
    }

    @Test void grassLayoutCannotBeReorderedShortenedOrUsedForAnOrdinaryLayer() {
        var base = cube();
        base.faces.put(Direction.UP, face(Direction.UP, "#top", 0));
        base.faces.put(Direction.DOWN, face(Direction.DOWN, "#bottom", -1));
        var skirt = layer(SIDES, "#overlay", 0);
        var mineral = layer(EnumSet.allOf(Direction.class), "#mineral", -1);
        assertDoesNotThrow(() -> ExposureGeometryLoader.validateLayout(List.of(base, skirt, mineral), true, MODEL));
        assertDoesNotThrow(() -> ExposureGeometryLoader.validateLayout(List.of(cube(), cube()), false, MODEL));
        assertThrows(JsonParseException.class, () -> ExposureGeometryLoader.validateLayout(List.of(cube(), cube()), true, MODEL));
        assertThrows(JsonParseException.class, () -> ExposureGeometryLoader.validateLayout(List.of(mineral, skirt, base), true, MODEL));
        assertThrows(JsonParseException.class, () -> ExposureGeometryLoader.validateLayout(List.of(skirt), false, MODEL));
        base.faces.remove(Direction.UP);
        assertThrows(JsonParseException.class, () -> ExposureGeometryLoader.validateLayout(List.of(base, skirt, mineral), true, MODEL));
    }

    private static BlockElement cube() { return layer(EnumSet.allOf(Direction.class), "#side", -1); }

    private static BlockElement layer(EnumSet<Direction> directions, String texture, int tint) {
        var faces = new EnumMap<Direction, BlockElementFace>(Direction.class);
        for (Direction direction : directions) faces.put(direction, face(direction, texture, tint));
        return new BlockElement(new Vector3f(), new Vector3f(16, 16, 16), faces, null, true);
    }

    private static BlockElementFace face(Direction direction, String texture, int tint) {
        return new BlockElementFace(direction, tint, texture, new BlockFaceUV(new float[]{0, 0, 16, 16}, 0));
    }
}
