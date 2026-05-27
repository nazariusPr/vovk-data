package org.nazarius.VovkDataInMemory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;

class InMemoryTableTest {

    private InMemoryTable table;
    private Row row;

    @BeforeEach
    void setUp() {
        table = new InMemoryTable();
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("name", "Alice");
        row = new DataRow(1L, values);
    }

    @Test
    void insertFindUpdateDelete() {
        assertEquals(1, table.insert(1L, row));
        assertTrue(table.findById(1L).isPresent());
        assertEquals("Alice", table.findById(1L).get().get("name"));

        LinkedHashMap<String, Object> updated = new LinkedHashMap<>();
        updated.put("name", "Alicia");
        Row updatedRow = new DataRow(1L, updated);
        assertEquals(1, table.update(1L, updatedRow));
        assertEquals("Alicia", table.findById(1L).get().get("name"));

        assertEquals(1, table.deleteById(1L));
        assertFalse(table.findById(1L).isPresent());
    }

    @Test
    void duplicateIdThrows() {
        table.insert(1L, row);
        assertThrows(IllegalStateException.class, () -> table.insert(1L, row));
    }

    @Test
    void findWhereAndDeleteWhere() {
        table.insert(1L, row);
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("name", "Bob");
        table.insert(2L, new DataRow(2L, values));

        assertEquals(2, table.findAll().size());
        assertEquals(1, table.findWhere(r -> "Alice".equals(r.get("name"))).size());
        assertEquals(1, table.deleteWhere(r -> "Bob".equals(r.get("name"))));
        assertEquals(1, table.findAll().size());
    }

    @Test
    void insertAll() {
        LinkedHashMap<String, Object> values2 = new LinkedHashMap<>();
        values2.put("name", "Bob");
        Map<Object, Row> batch = Map.of(1L, row, 2L, new DataRow(2L, values2));

        assertEquals(2, table.insertAll(batch));
        assertEquals(2, table.findAllIds().size());
    }
}
