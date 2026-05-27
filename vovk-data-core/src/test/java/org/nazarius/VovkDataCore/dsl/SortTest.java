package org.nazarius.VovkDataCore.dsl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.utils.SortDirection;

class SortTest {

    @Test
    void ascAndDescFactories() {
        Sort asc = Sort.asc("name");
        Sort desc = Sort.desc("createdAt");

        assertEquals("name", asc.getField());
        assertEquals(SortDirection.ASC, asc.getDirection());
        assertEquals("createdAt", desc.getField());
        assertEquals(SortDirection.DESC, desc.getDirection());
    }
}
