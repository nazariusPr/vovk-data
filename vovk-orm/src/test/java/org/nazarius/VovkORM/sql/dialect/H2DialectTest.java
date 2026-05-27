package org.nazarius.VovkORM.sql.dialect;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkORM.sql.builder.Insert;

class H2DialectTest {

    private final H2Dialect dialect = new H2Dialect();

    @Test
    void identityAndColumnTypes() {
        assertEquals("IDENTITY", dialect.getIdentityColumnString());
        assertEquals("INT", dialect.getColumnType(int.class));
        assertEquals("VARCHAR", dialect.getColumnType(String.class));
        assertEquals("VARCHAR", dialect.getColumnType(Object.class));
    }

    @Test
    void limitOffsetClause() {
        assertEquals("LIMIT 10 OFFSET 5", dialect.getLimitOffsetClause(10, 5));
        assertEquals("LIMIT 10", dialect.getLimitOffsetClause(10, 0));
        assertEquals("", dialect.getLimitOffsetClause(0, 0));
    }

    @Test
    void getLiteralEscapesQuotes() {
        assertEquals("NULL", dialect.getLiteral(null));
        assertEquals("42", dialect.getLiteral(42));
        assertEquals("'O''Connor'", dialect.getLiteral("O'Connor"));
    }

    @Test
    void getInsert() {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        values.put("id", 1);
        values.put("name", "Alice");
        Insert insert = Insert.into("users").values(new DataRow(1, values));

        assertEquals("INSERT INTO users (id, name) VALUES (1, 'Alice')", dialect.getInsert(insert));
    }
}
