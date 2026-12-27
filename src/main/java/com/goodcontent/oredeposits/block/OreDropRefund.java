package com.goodcontent.oredeposits.block;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** The loot table/modifiers own ore and bonus stacks; add at most one refund to a harvested margin. */
final class OreDropRefund {
    private OreDropRefund() {}

    static <T> List<T> add(List<T> drops, Predicate<T> harvestedChunk, Predicate<T> alreadyIntactOrRefunded,
                            Supplier<T> host) {
        if (drops.stream().anyMatch(alreadyIntactOrRefunded) || drops.stream().noneMatch(harvestedChunk)) return drops;
        var withHost = new ArrayList<>(drops);
        withHost.add(host.get());
        return List.copyOf(withHost);
    }
}
