package com.goodcontent.oredeposits.worldgen;

import com.goodcontent.oredeposits.block.GeologicalOreBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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
            .comapFlatMap(input -> {
                        try {
                            return DataResult.success(new GeologicalOreConfiguration(input.targets(), input.morphology(),
                                    input.budget(), input.spread(), input.depositClass(), input.discardChance()));
                        } catch (IllegalArgumentException rejection) {
                            return DataResult.error(rejection::getMessage);
                        }
                    },
                    config -> new GeologicalOreInput<>(config.targets(), config.morphology(), config.blockBudget(), config.budgetSpread(),
                            config.depositClass(), config.discardChanceOnAirExposure()));

    public GeologicalOreConfiguration {
        targets = List.copyOf(targets);
        if (targets.isEmpty()) throw new IllegalArgumentException("targets must not be empty");
        HostedTargetRules.family(targets, GeologicalOreConfiguration::familyOf);
        new DepositBudget(blockBudget, budgetSpread);
    }

    String hostedFamily() { return familyOf(targets.get(0)); }

    private static String familyOf(OreConfiguration.TargetBlockState target) {
        return target.state.getBlock() instanceof GeologicalOreBlock ore ? ore.family() : null;
    }
}
