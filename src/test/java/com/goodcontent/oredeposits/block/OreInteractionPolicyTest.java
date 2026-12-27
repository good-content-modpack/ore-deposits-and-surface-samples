package com.goodcontent.oredeposits.block;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OreInteractionPolicyTest {
    record Stack(String kind, int amount) {}

    private static List<Stack> refund(List<Stack> drops) {
        return OreDropRefund.add(drops, stack -> stack.kind.equals("family-chunk") && stack.amount > 0,
                stack -> stack.kind.equals("intact-ore") || stack.kind.equals("host"), () -> new Stack("host", 1));
    }

    @Test void qualifyingChunkAndBonusStillRefundExactlyOneHostWithoutChangingDrops() {
        var chunk = new Stack("family-chunk", 4);
        var bonus = new Stack("modifier-nugget", 2);
        var modified = List.of(bonus, chunk);
        var result = refund(modified);
        assertEquals(List.of(bonus, chunk, new Stack("host", 1)), result);
        assertSame(bonus, result.get(0));
        assertSame(chunk, result.get(1));
        assertEquals(List.of(bonus, chunk), modified);
    }

    @Test void intactOrAlreadyReturnedHostAndUnrelatedExtrasNeverRefundAgain() {
        var chunk = new Stack("family-chunk", 1);
        for (var drops : List.of(List.of(new Stack("intact-ore", 1), chunk), List.of(new Stack("host", 3), chunk),
                List.of(new Stack("unrelated-chunk", 1)), List.of(new Stack("family-chunk", 0)))) {
            assertSame(drops, refund(drops));
        }
    }
}
