package org.nazarius.VovkDataCore.engine.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;

class DataRowTest {

    @Test
    void getPutAndValues() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("name", "Alice");
        DataRow row = new DataRow(1L, values);

        row.put("email", "alice@example.com");

        assertEquals(1L, row.getId());
        assertEquals("Alice", row.get("name"));
        assertEquals("alice@example.com", row.get("email"));
        assertEquals(2, row.values().size());
    }

    @Test
    void indexAccess() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("a", 1);
        values.put("b", 2);
        DataRow row = new DataRow(null, values);

        assertEquals(1, row.get(0));
        assertEquals(2, row.get(1));
        assertThrows(IndexOutOfBoundsException.class, () -> row.get(5));
    }
}
