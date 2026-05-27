package org.nazarius.VovkDataInMemory.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataInMemory.fixtures.SampleEntity;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataInMemory.api.Table;
import org.nazarius.VovkDataInMemory.internal.InMemoryStorage;

class InMemoryUtilsTest {

    private final TableMetadata<SampleEntity> metadata = DefaultEntityScanner.scanStatic(SampleEntity.class);

    @Test
    void requireTableReturnsRegisteredTable() {
        InMemoryStorage storage = new InMemoryStorage();
        Table registered = storage.registerTable(metadata.getTableName());

        Table table = InMemoryUtils.requireTable(storage, metadata);

        assertEquals(registered, table);
    }

    @Test
    void requireTableThrowsWhenMissing() {
        InMemoryStorage storage = new InMemoryStorage();

        assertThrows(IllegalStateException.class, () -> InMemoryUtils.requireTable(storage, metadata));
    }
}
