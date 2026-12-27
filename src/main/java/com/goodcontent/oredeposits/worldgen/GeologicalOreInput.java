package com.goodcontent.oredeposits.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/** Wire representation; semantic checks happen before constructing a placed configuration. */
record GeologicalOreInput<T>(List<T> targets, DepositMorphology morphology, int budget, int spread,
                            DepositClass depositClass, float discardChance) {
    static <T> Codec<GeologicalOreInput<T>> codec(Codec<T> targetCodec) {
        return RecordCodecBuilder.<GeologicalOreInput<T>>create(instance -> instance.group(
                targetCodec.listOf().fieldOf("targets").forGetter(GeologicalOreInput::targets),
                DepositMorphology.CODEC.fieldOf("morphology").forGetter(GeologicalOreInput::morphology),
                Codec.intRange(4, 128).fieldOf("block_budget").forGetter(GeologicalOreInput::budget),
                Codec.intRange(0, 124).optionalFieldOf("budget_spread", 0).forGetter(GeologicalOreInput::spread),
                DepositClass.CODEC.optionalFieldOf("deposit_class", DepositClass.HOME).forGetter(GeologicalOreInput::depositClass),
                Codec.floatRange(0.0F, 1.0F).optionalFieldOf("discard_chance_on_air_exposure", 0.0F)
                        .forGetter(GeologicalOreInput::discardChance)
        ).apply(instance, GeologicalOreInput::new)).flatXmap(GeologicalOreInput::validate, GeologicalOreInput::validate);
    }

    private DataResult<GeologicalOreInput<T>> validate() {
        if (targets.isEmpty()) return DataResult.error(() -> "targets must not be empty");
        if (!DepositBudget.valid(budget, spread))
            return DataResult.error(() -> "block_budget ± budget_spread must stay in 4..128: " + budget + " ± " + spread);
        return DataResult.success(this);
    }
}
