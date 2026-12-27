package com.goodcontent.oredeposits.worldgen;

import com.mojang.serialization.Codec;
import java.util.List;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;

public record GeologicalOreConfiguration(
        List<OreConfiguration.TargetBlockState> targets,
        DepositMorphology morphology,
        int blockBudget,
        int budgetSpread,
        DepositClass depositClass,
        float discardChanceOnAirExposure) implements FeatureConfiguration {

    public static final Codec<GeologicalOreConfiguration> CODEC = GeologicalOreInput.codec(OreConfiguration.TargetBlockState.CODEC)
            .xmap(input -> new GeologicalOreConfiguration(input.targets(), input.morphology(), input.budget(), input.spread(),
                            input.depositClass(), input.discardChance()),
                    config -> new GeologicalOreInput<>(config.targets(), config.morphology(), config.blockBudget(), config.budgetSpread(),
                            config.depositClass(), config.discardChanceOnAirExposure()));

    public GeologicalOreConfiguration {
        targets = List.copyOf(targets);
        if (targets.isEmpty()) throw new IllegalArgumentException("targets must not be empty");
        new DepositBudget(blockBudget, budgetSpread);
    }
}
