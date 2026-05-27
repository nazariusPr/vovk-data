package org.nazarius.VovkDataCore.utils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.fixtures.TestUser;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class MetadataUtilsTest {

    private final TableMetadata<TestUser> metadata = DefaultEntityScanner.scanStatic(TestUser.class);

    @Test
    void requirePrimaryKey() {
        ColumnMetadata pk = MetadataUtils.requirePrimaryKey(metadata);
        assertEquals("id", pk.getField().getName());
    }

    @Test
    void requirePrimaryKeyValue() {
        TestUser user = new TestUser(99L, "Alice", "alice@example.com", 20);
        assertEquals(99L, MetadataUtils.requirePrimaryKeyValue(metadata, user));
    }

    @Test
    void requirePrimaryKeyValueThrowsWhenNull() {
        TestUser user = new TestUser(null, "Alice", "alice@example.com", 20);
        assertThrows(IllegalStateException.class, () -> MetadataUtils.requirePrimaryKeyValue(metadata, user));
    }

    @Test
    void setPrimaryKeyValue() {
        TestUser user = new TestUser(null, "Alice", "alice@example.com", 20);
        MetadataUtils.setPrimaryKeyValue(metadata, user, 5L);
        assertEquals(5L, user.getId());
    }
}
