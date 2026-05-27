package org.nazarius.VovkDataCore.engine.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.Row;

class ListDataStoreTest {

    @Test
    void sizeGetAndRows() {
        Row row1 = new DataRow(1, new LinkedHashMap<>(java.util.Map.of("name", "Alice")));
        Row row2 = new DataRow(2, new LinkedHashMap<>(java.util.Map.of("name", "Bob")));
        ListDataStore store = new ListDataStore(List.of(row1, row2));

        assertEquals(2, store.size());
        assertEquals(row1, store.get(0));
        assertEquals(2, store.rows().size());
        assertThrows(UnsupportedOperationException.class, () -> store.rows().add(row1));
    }
}
