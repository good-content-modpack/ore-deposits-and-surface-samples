package com.goodcontent.oredeposits.worldgen;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DepositMorphologyGalleryUnitTest {
    @Test void goldCaptionsDoNotInventADifferentAltitudeForEcho() throws Exception {
        var manifest = JsonParser.parseString(Files.readString(Path.of("tools/geological_worldgen.json"))).getAsJsonObject();
        for (var example : java.util.Map.of("twilight_gold", "0..31", "fallout_gold", "-50..-17").entrySet()) {
            var family = manifest.getAsJsonObject(example.getKey());
            assertEquals("HOME — Y " + example.getValue(), DepositMorphologyGallery.classCaption(family, DepositClass.HOME));
            assertEquals("ECHO — Y " + example.getValue(), DepositMorphologyGallery.classCaption(family, DepositClass.ECHO));
        }
    }

    @Test void fractionalProjectionHasCommonEdgesAndKeepsTheBottomMargin() {
        int left = 7, baseline = 75;
        double scale = 60.0 / 11;
        var a = DepositMorphologyGallery.projectedCell(left, baseline, 0, 0, scale);
        assertEquals(baseline, a.y + a.height);
        assertEquals(left, a.x);
        for (int i = 0; i < 10; i++) {
            var current = DepositMorphologyGallery.projectedCell(left, baseline, i, i, scale);
            var next = DepositMorphologyGallery.projectedCell(left, baseline, i + 1, i + 1, scale);
            assertEquals(current.x + current.width, next.x);
            assertEquals(current.y, next.y + next.height);
        }
        var top = DepositMorphologyGallery.projectedCell(left, baseline, 10, 10, scale);
        assertEquals(15, top.y);
        assertEquals(67, top.x + top.width);
    }

    @Test void manifestPlansAllColorsAndSamplesBothEndsOfEachClassRange() throws Exception {
        var manifest = JsonParser.parseString(Files.readString(Path.of("tools/geological_worldgen.json"))).getAsJsonObject();
        int plannedImages = 0;
        for (var entry : manifest.entrySet()) {
            var family = entry.getKey();
            var definition = entry.getValue().getAsJsonObject();
            var morphology = Arrays.stream(DepositMorphology.values())
                    .filter(it -> it.getSerializedName().equals(definition.get("morphology").getAsString())).findFirst().orElseThrow();
            plannedImages += morphology.archetypes().size();
            assertNotNull(DepositMorphologyGallery.familyColor(family), family);
            for (String route : new String[]{"home", "echo"}) {
                if (!definition.has(route)) continue;
                int target = definition.get(route + "_budget").getAsInt();
                int spread = definition.get(route + "_spread").getAsInt();
                var samples = IntStream.range(0, route.equals("echo") ? 64 : 192)
                        .map(i -> DepositMorphologyGallery.sampleBudget(target, spread, i)).summaryStatistics();
                assertEquals(target - spread, samples.getMin(), family + ":" + route);
                assertEquals(target + spread, samples.getMax(), family + ":" + route);
            }
        }
        assertEquals(56, plannedImages);
    }
}
