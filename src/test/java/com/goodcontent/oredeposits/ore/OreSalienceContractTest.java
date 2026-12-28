package com.goodcontent.oredeposits.ore;

import com.goodcontent.oredeposits.salience.DepositIdentity;
import com.goodcontent.oredeposits.salience.FamiliarityState;
import com.goodcontent.oredeposits.salience.SalienceAspect;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

final class OreSalienceContractTest {
    @Test
    void everyDepositHasExactlyOneAspectAndExcavatedVariantsResolveBySuffix() {
        assertEquals(8, DepositIdentity.values().length);
        assertEquals(8, Arrays.stream(DepositIdentity.values()).map(DepositIdentity::family).distinct().count());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "ironstone")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("excavated_variants", "andesite_ironstone")).isEmpty());
        for (DepositIdentity identity : DepositIdentity.values()) {
            assertEquals(identity, DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", identity.family())).orElseThrow());
            assertEquals(identity, DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "deepslate_" + identity.family())).orElseThrow());
            assertEquals(identity, DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "core_" + identity.family())).orElseThrow());
            assertEquals(identity, DepositIdentity.fromBlockId(new ResourceLocation("excavated_variants", "andesite_" + identity.family())).orElseThrow());
        }
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("minecraft", "iron_ore")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "ore_chunk_ghostpitch")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "hotstone")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("excavated_variants", "andesite_hotstone")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("ore_deposits", "evaporite_beds")).isEmpty());
        assertTrue(DepositIdentity.fromBlockId(new ResourceLocation("excavated_variants", "andesite_evaporite_beds")).isEmpty());
        assertEquals(SalienceAspect.ENDURANCE, DepositIdentity.HIGHLAND_SKARN.aspect());
        assertEquals("HIGHLAND_SKARN", DepositIdentity.HIGHLAND_SKARN.familiarityKey());
        assertEquals(SalienceAspect.POWER, DepositIdentity.GHOSTPITCH.aspect());
        assertEquals(SalienceAspect.POWER, DepositIdentity.EMBERCROWN.aspect());
        assertEquals("GHOSTPITCH", DepositIdentity.GHOSTPITCH.familiarityKey());
        assertEquals("EMBERCROWN", DepositIdentity.EMBERCROWN.familiarityKey());
        assertEquals(8, Arrays.stream(DepositIdentity.values()).map(DepositIdentity::familiarityKey).distinct().count());
    }

    @Test
    void familiarityUsesExponentialCooldownAndDecaysOffline() {
        long start = 1_000_000L;
        FamiliarityState state = FamiliarityState.fresh(start);
        long[] waits = {0L, 30_000L, 120_000L, 480_000L, 1_920_000L};
        long now = start;
        for (long wait : waits) {
            now += wait;
            assertTrue(state.mayCue(now));
            state = state.afterCue(now);
            assertFalse(state.mayCue(now));
        }
        assertEquals(5, state.level());
        assertEquals(4, state.decay(now + FamiliarityState.DECAY_STEP_MILLIS).level());
        assertEquals(0, state.decay(now + 5 * FamiliarityState.DECAY_STEP_MILLIS).level());
    }

    @Test
    void savedLastCueIsTheOfflineAnchorWhenTheNewFieldIsAbsent() {
        long lastCue = 1_000_000L;
        long now = lastCue + 5 * FamiliarityState.DECAY_STEP_MILLIS;
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putInt("Level", 5);
        tag.putLong("LastCue", lastCue);
        var loaded = FamiliarityState.load(tag, now);
        assertEquals(0, loaded.level());
        assertEquals(1, loaded.afterCue(now).level());
        assertTrue(loaded.afterCue(now).mayCue(now + 30_000));
        tag.putString("LastCue", "invalid");
        assertEquals(5, FamiliarityState.load(tag, now).level());
    }

    @Test
    void persistenceRoundTripsAndBackwardClockCannotLockPlayerOut() {
        FamiliarityState original = new FamiliarityState(3, 50_000L, 40_000L);
        assertEquals(original, FamiliarityState.load(original.save(), 50_000L));
        FamiliarityState corrected = original.decay(30_000L);
        assertEquals(3, corrected.level());
        assertTrue(corrected.mayCue(30_000L));
    }
}
