package org.nazarius.VovkORM.sql.dialect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkORM.sql.builder.Insert;

class PostgresDialectTest {

    private final PostgresDialect dialect = new PostgresDialect();

    @Test
    void identityAndColumnTypes() {
        assertEquals("SERIAL", dialect.getIdentityColumnString());
        assertEquals("INTEGER", dialect.getColumnType(int.class));
        assertEquals("TEXT", dialect.getColumnType(String.class));
    }

    @Test
    void limitOffsetClause() {
        assertEquals("LIMIT 5 OFFSET 2", dialect.getLimitOffsetClause(5, 2));
    }

    @Test
    void getInsert() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("id", 1);
        values.put("active", true);
        Insert insert = Insert.into("users").values(new DataRow(1, values));

        assertEquals("INSERT INTO users (id, active) VALUES (1, true)", dialect.getInsert(insert));
    }
}
