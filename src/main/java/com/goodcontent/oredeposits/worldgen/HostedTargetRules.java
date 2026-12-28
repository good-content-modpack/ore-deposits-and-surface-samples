package com.goodcontent.oredeposits.worldgen;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/** Validate output ownership and recognize the deterministic ordinary substrate pair. */
final class HostedTargetRules {
    enum Host { STONE, DEEPSLATE, OTHER }

    private HostedTargetRules() {}

    static <T> String family(List<T> targets, Function<T, String> familyOf) {
        String family = familyOf.apply(targets.get(0));
        for (var target : targets) {
            if (!Objects.equals(family, familyOf.apply(target)))
                throw new IllegalArgumentException("Hosted deposit targets must all have the same ore family");
        }
        return family;
    }

    static boolean admitsAlternates(String family, List<Host> rules) {
        return (rules.size() == 2 || (rules.size() == 3 && family.equals("embercrown")))
                && rules.contains(Host.STONE) && rules.contains(Host.DEEPSLATE);
    }
}
