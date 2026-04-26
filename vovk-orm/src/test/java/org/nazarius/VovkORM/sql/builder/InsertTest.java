package org.nazarius.VovkORM.sql.builder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;

class InsertTest {

    private static Row createRow(String... keyValuePairs) {
        // keyValuePairs example: "id", "1", "name", "John"
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValuePairs.length; i += 2) {
            map.put(keyValuePairs[i], keyValuePairs[i + 1]);
        }
        return new DataRow(1, map);
    }

    @Test
    void values_WithSingleValidRow_ShouldAddRowSuccessfully() {
        Row row = createRow("id", "1", "name", "John");
        Insert insert = Insert.into("users").values(row);

        assertEquals("users", insert.getTable());
        assertEquals(1, insert.getRows().size());
        assertSame(row, insert.getRows().getFirst());
        assertFalse(insert.isBatch());
    }

    @Test
    void values_WithMultipleValidRows_ShouldAddAllRowsSuccessfully() {
        Row row1 = createRow("id", "1", "name", "John");
        Row row2 = createRow("id", "2", "name", "Alice");

        Insert insert = Insert.into("users").values(row1, row2);

        assertEquals(2, insert.getRows().size());
        assertTrue(insert.isBatch());
    }

    @Test
    void values_WithNullRowsArray_ShouldThrowException() {
        Insert insert = Insert.into("users");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> insert.values((Row[]) null));
        assertEquals("At least one row must be provided for INSERT", ex.getMessage());
    }

    @Test
    void values_WithEmptyRowsArray_ShouldThrowException() {
        Insert insert = Insert.into("users");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> insert.values());
        assertEquals("At least one row must be provided for INSERT", ex.getMessage());
    }

    @Test
    void values_WithNullRowElement_ShouldThrowException() {
        Insert insert = Insert.into("users");
        Row validRow = createRow("id", "1");
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> insert.values(validRow, null));
        assertEquals("Insert row must not be null or empty", ex.getMessage());
    }

    @Test
    void values_WithEmptyRow_ShouldThrowException() {
        Insert insert = Insert.into("users");
        Row emptyRow = new DataRow(1, new LinkedHashMap<>());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> insert.values(emptyRow));
        assertEquals("Insert row must not be null or empty", ex.getMessage());
    }

    @Test
    void toSQL_WithoutRows_ShouldThrowException() {
        Insert insert = Insert.into("users");

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> insert.toSQL(null));
        assertEquals("At least one row must be provided for INSERT", ex.getMessage());
    }
}
