package org.nazarius.VovkDataCore.engine.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.fixtures.TestUser;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

class DefaultEntityMapperTest {

    private final DefaultEntityMapper mapper = new DefaultEntityMapper();
    private final TableMetadata<TestUser> metadata = DefaultEntityScanner.scanStatic(TestUser.class);

    @Test
    void mapEntityToRowAndBack() {
        TestUser user = new TestUser(1L, "Alice", "alice@example.com", 30);

        Row row = mapper.mapToRow(user, metadata);
        TestUser mapped = mapper.mapToEntity(row, metadata);

        assertEquals(1L, mapped.getId());
        assertEquals("Alice", mapped.getName());
        assertEquals("alice@example.com", mapped.getEmail());
        assertEquals(30, mapped.getAge());
        assertEquals(1L, row.getId());
        assertEquals("Alice", row.get("user_name"));
    }

    @Test
    void mapRowWithStringNumbers() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("id", "1");
        values.put("user_name", "Bob");
        values.put("email", "bob@example.com");
        values.put("age", "42");

        Row row = new DataRow(1L, values);
        TestUser user = mapper.mapToEntity(row, metadata);

        assertEquals(1L, user.getId());
        assertEquals("Bob", user.getName());
        assertEquals(42, user.getAge());
    }
}
