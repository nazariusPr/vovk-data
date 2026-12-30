package org.nazarius.VovkORM.sql.dialect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.enums.GenerationType;

class ColumnTypeTest {

    @Test
    void textColumnsHaveALength() {
        for (Dialect dialect : List.of(new H2Dialect(), new PostgresDialect())) {
            assertEquals("VARCHAR(40)", dialect.getColumnType(String.class, 40));
            assertEquals("VARCHAR(40)", dialect.getColumnType(GenerationType.class, 40));
        }
        assertEquals("VARCHAR2(40 CHAR)", new OracleDialect().getColumnType(String.class, 40));
    }

    @Test
    void unknownTypesAreNotGuessed() {
        for (Dialect dialect : List.of(new H2Dialect(), new PostgresDialect(), new OracleDialect())) {
            assertNull(dialect.getColumnType(Object.class, 255));
        }
    }

    @Test
    void oracleStoresBooleansAsNumbers() {
        OracleDialect dialect = new OracleDialect();

        assertEquals("NUMBER(1)", dialect.getColumnType(boolean.class, 255));
        assertEquals("0", dialect.getLiteral(false));
        assertEquals("1", dialect.getLiteral(true));
    }
}
