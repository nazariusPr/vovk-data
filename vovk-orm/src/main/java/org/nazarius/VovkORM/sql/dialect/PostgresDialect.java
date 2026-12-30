package org.nazarius.VovkORM.sql.dialect;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkORM.sql.builder.Insert;

public class PostgresDialect implements Dialect {
    private static final Map<Class<?>, String> TYPE_MAPPING = new HashMap<>();

    static {
        TYPE_MAPPING.put(Integer.class, "INTEGER");
        TYPE_MAPPING.put(int.class, "INTEGER");
        TYPE_MAPPING.put(Long.class, "BIGINT");
        TYPE_MAPPING.put(long.class, "BIGINT");
        TYPE_MAPPING.put(Boolean.class, "BOOLEAN");
        TYPE_MAPPING.put(boolean.class, "BOOLEAN");
        TYPE_MAPPING.put(String.class, "TEXT");
    }

    @Override
    public String getIdentityColumnString() {
        return "SERIAL";
    }

    @Override
    public String getLimitOffsetClause(long limit, long offset) {
        StringBuilder sql = new StringBuilder();

        if (limit > 0) {
            sql.append("LIMIT ").append(limit).append(" ");
        }

        if (offset > 0) {
            sql.append("OFFSET ").append(offset);
        }

        return sql.toString().trim();
    }

    @Override
    public String getColumnType(Class<?> javaType) {
        return TYPE_MAPPING.getOrDefault(javaType, "TEXT");
    }

    @Override
    public String getInsert(Insert insert, Function<Object, String> values) {
        List<Row> rows = insert.getRows();
        Row firstRow = rows.getFirst();

        StringBuilder sql = new StringBuilder();
        sql.append("INSERT INTO ")
                .append(insert.getTable())
                .append(" (")
                .append(String.join(", ", firstRow.values().keySet()))
                .append(") VALUES ");

        boolean first = true;
        for (Row row : rows) {
            if (!first) {
                sql.append(", ");
            }
            first = false;

            sql.append("(");
            boolean firstVal = true;
            for (Object value : row.values().values()) {
                if (!firstVal) {
                    sql.append(", ");
                }
                firstVal = false;
                sql.append(values.apply(value));
            }
            sql.append(")");
        }

        return sql.toString();
    }

    @Override
    public void bind(PreparedStatement statement, int index, Object value) throws SQLException {
        // Send text untyped so the server infers uuid, enum, jsonb etc. from the column, as it does for literals
        if (value instanceof String || value instanceof Enum<?> || value instanceof UUID) {
            String text = value instanceof Enum<?> e ? e.name() : value.toString();
            statement.setObject(index, text, Types.OTHER);
            return;
        }
        Dialect.super.bind(statement, index, value);
    }

    @Override
    public PreparedStatement prepareReturningKey(Connection connection, String sql, String keyColumn)
            throws SQLException {
        // Naming the column would make the driver quote it, which breaks on mixed-case names
        return connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
    }
}
