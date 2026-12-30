package org.nazarius.VovkDataCore.engine.scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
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

    static class Base {
        @PrimaryKey
        private Long id;

        private transient String scratch;
    }

    static class Child extends Base {
        private String name;
    }

    @Test
    void scansInheritedFieldsParentFirst() {
        TableMetadata<Child> metadata = DefaultEntityScanner.scanStatic(Child.class);

        assertEquals(List.of("id", "name"), List.copyOf(metadata.getColumns().keySet()));
        assertEquals("id", metadata.getPrimaryKey().getField().getName());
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
