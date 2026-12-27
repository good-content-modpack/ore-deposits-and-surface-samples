package com.goodcontent.oredeposits.worldgen;

import net.minecraft.util.RandomSource;

/** Inclusive, centered block-count variation for one configured occurrence class. */
public record DepositBudget(int target, int spread) {
    public DepositBudget {
        if (!valid(target, spread)) throw new IllegalArgumentException("target ± spread must stay in 4..128");
    }

    static boolean valid(int target, int spread) {
        return spread >= 0 && target - (long) spread >= 4 && target + (long) spread <= 128;
    }

    public int sample(RandomSource random) {
        return target + (spread == 0 ? 0 : random.nextInt(spread * 2 + 1) - spread);
    }
}
