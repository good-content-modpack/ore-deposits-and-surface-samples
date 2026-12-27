package com.goodcontent.oredeposits.salience;

import com.goodcontent.oredeposits.api.event.DepositSurveyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;

import java.util.UUID;
import java.util.function.Consumer;

/** Owns the persisted identity of each sampled deposit-family survey. */
public final class DepositSurveyEpisodes {
    private static final String ROOT = "RealisticOresThreadEpisodes";

    private DepositSurveyEpisodes() {}

    public static void sampleRead(ServerPlayer player, String family) {
        start(player.getPersistentData(), player.getUUID(), family,
                id -> post(player, DepositSurveyEvent.Kind.SAMPLE_READ, family, id));
    }

    public static void depositExtracted(ServerPlayer player, String family) {
        complete(player.getPersistentData(), family,
                id -> post(player, DepositSurveyEvent.Kind.DEPOSIT_EXTRACTED, family, id));
    }

    static void start(CompoundTag playerData, UUID playerId, String family, Consumer<String> publish) {
        CompoundTag persisted = playerData.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag episodes = persisted.getCompound(ROOT);
        if (!shouldStart(episodes.getString(family))) return;
        String id = playerId + ":deposit:" + family + ":" + UUID.randomUUID();
        episodes.putString(family, id);
        persisted.put(ROOT, episodes);
        playerData.put(Player.PERSISTED_NBT_TAG, persisted);
        publish.accept(id);
    }

    static void complete(CompoundTag playerData, String family, Consumer<String> publish) {
        CompoundTag persisted = playerData.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag episodes = persisted.getCompound(ROOT);
        String episodeId = episodes.getString(family);
        if (!validEpisodeId(episodeId)) return;
        episodes.remove(family);
        persisted.put(ROOT, episodes);
        playerData.put(Player.PERSISTED_NBT_TAG, persisted);
        publish.accept(episodeId);
    }

    private static void post(ServerPlayer player, DepositSurveyEvent.Kind kind, String family, String episodeId) {
        MinecraftForge.EVENT_BUS.post(new DepositSurveyEvent(player, kind, family, episodeId));
    }

    static boolean validEpisodeId(String value) {
        if (value == null || value.isBlank() || value.length() > 128) return false;
        return value.chars().allMatch(character -> character >= 0x21 && character <= 0x7e);
    }

    static boolean shouldStart(String existingEpisodeId) {
        return !validEpisodeId(existingEpisodeId);
    }
}
