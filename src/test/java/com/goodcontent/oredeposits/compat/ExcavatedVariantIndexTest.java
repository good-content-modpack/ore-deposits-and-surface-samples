package com.goodcontent.oredeposits.compat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExcavatedVariantIndexTest {
    @Test void multipleBlocksMayHaveTheirOwnVariantButCannotRoundTripViaOneSharedItem() {
        var worldgen = new ExcavatedVariantSupport.UniqueIndex<String,String>();
        var crafting = new ExcavatedVariantSupport.UniqueIndex<String,String>();
        worldgen.add("distinct-host-a", "margin-a");
        worldgen.add("distinct-host-b", "margin-b");
        crafting.add("shared-host-item", "margin-a");
        assertEquals("margin-a", crafting.get("shared-host-item"));
        crafting.add("shared-host-item", "margin-b");
        crafting.add("shared-host-item", "margin-a");
        assertNull(crafting.get("shared-host-item"));
        assertEquals("margin-a", worldgen.get("distinct-host-a"));
        assertEquals("margin-b", worldgen.get("distinct-host-b"));
    }

    @Test void rediscoveringTheSameVariantDoesNotCreateAnAmbiguity() {
        var choices = new ExcavatedVariantSupport.UniqueIndex<String,String>();
        choices.add("host", "same-margin");
        choices.add("host", "same-margin");
        assertEquals("same-margin", choices.get("host"));
    }
}
