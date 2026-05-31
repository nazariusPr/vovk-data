package org.nazarius.VovkDataCore.engine.scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.fixtures.TestUser;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class DefaultEntityScannerTest {

    @Test
    void scanEntityMetadata() {
        TableMetadata<TestUser> metadata = DefaultEntityScanner.getInstance().scan(TestUser.class);

        assertEquals("test_users", metadata.getTableName());
        assertEquals(TestUser.class, metadata.getClazz());
        assertNotNull(metadata.getPrimaryKey());
        assertEquals("id", metadata.getPrimaryKey().getField().getName());

        ColumnMetadata nameColumn = metadata.getColumns().get("name");
        assertEquals("user_name", nameColumn.getColumnName());
        assertNotNull(nameColumn.getValidationMetadata());
        assertTrue(nameColumn.getValidationMetadata().isNotNull());
    }

    @Test
    void scanStaticMatchesInstanceScan() {
        TableMetadata<TestUser> fromStatic = DefaultEntityScanner.scanStatic(TestUser.class);
        TableMetadata<TestUser> fromInstance =
                DefaultEntityScanner.getInstance().scan(TestUser.class);

        assertEquals(fromStatic.getTableName(), fromInstance.getTableName());
        assertEquals(fromStatic.getColumns().keySet(), fromInstance.getColumns().keySet());
    }
}
