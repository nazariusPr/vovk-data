package org.nazarius.VovkDataInMemory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataInMemory.api.Table;

class InMemoryStorageTest {

    @Test
    void registerGetAndUnregisterTable() {
        InMemoryStorage storage = new InMemoryStorage();

        assertFalse(storage.hasTable("users"));

        Table table = storage.registerTable("users");
        assertNotNull(table);
        assertTrue(storage.hasTable("users"));
        assertEquals(table, storage.getTable("users"));
        assertEquals(1, storage.getTables().size());

        storage.unregisterTable("users");
        assertFalse(storage.hasTable("users"));
    }

    @Test
    void registerTableReturnsSameInstance() {
        InMemoryStorage storage = new InMemoryStorage();
        Table first = storage.registerTable("orders");
        Table second = storage.registerTable("orders");
        assertEquals(first, second);
    }
}
