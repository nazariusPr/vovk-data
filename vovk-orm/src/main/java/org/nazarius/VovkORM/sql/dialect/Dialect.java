package org.nazarius.VovkORM.sql.dialect;

import org.nazarius.VovkORM.sql.builder.Insert;

public interface Dialect {
    String getIdentityColumnString();

    String getLimitOffsetClause(long limit, long offset);

    String getColumnType(Class<?> javaType);

    default String getLiteral(Object value) {
        if (value == null) {
            return "NULL";
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        return "'" + value.toString().replace("'", "''") + "'";
    }

    String getInsert(Insert insert);
}
