package com.goodcontent.oredeposits.salience;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.nbt.CompoundTag;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

final class DepositSurveyEpisodesTest {
    @Test
    void acceptsOnlyPortableBoundedEpisodeIds() {
        assertTrue(DepositSurveyEpisodes.validEpisodeId("player:deposit:ironstone:42"));
        assertFalse(DepositSurveyEpisodes.validEpisodeId(""));
        assertFalse(DepositSurveyEpisodes.validEpisodeId("contains space"));
        assertFalse(DepositSurveyEpisodes.validEpisodeId("contains\nnewline"));
        assertFalse(DepositSurveyEpisodes.validEpisodeId("contains\u007fdelete"));
        assertFalse(DepositSurveyEpisodes.validEpisodeId("x".repeat(129)));
    }

    @Test
    void completionClearsAuthorityBeforeCallbackAndPreservesTheNewSurvey() {
        var player = UUID.randomUUID();
        var data = new CompoundTag();
        var starts = new ArrayList<String>();
        var completed = new ArrayList<String>();
        DepositSurveyEpisodes.start(data, player, "copper_bloom", starts::add);
        DepositSurveyEpisodes.complete(data, "copper_bloom", original -> {
            completed.add(original);
            DepositSurveyEpisodes.complete(data, "copper_bloom", completed::add);
            DepositSurveyEpisodes.start(data, player, "copper_bloom", starts::add);
        });
        assertEquals(2, starts.size());
        assertNotEquals(starts.get(0), starts.get(1));
        assertEquals(List.of(starts.get(0)), completed);
        DepositSurveyEpisodes.complete(data, "copper_bloom", completed::add);
        assertEquals(starts, completed);
    }

    @Test
    void startsOnlyWhenTheFamilyHasNoLiveSurvey() {
        assertTrue(DepositSurveyEpisodes.shouldStart(""));
        assertFalse(DepositSurveyEpisodes.shouldStart("player:deposit:ironstone:42"));
    }
}
