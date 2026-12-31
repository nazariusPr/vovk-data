package org.nazarius.VovkORM.sql.dialect;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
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
        TYPE_MAPPING.put(Short.class, "SMALLINT");
        TYPE_MAPPING.put(short.class, "SMALLINT");
        TYPE_MAPPING.put(Byte.class, "SMALLINT");
        TYPE_MAPPING.put(byte.class, "SMALLINT");
        TYPE_MAPPING.put(Double.class, "DOUBLE PRECISION");
        TYPE_MAPPING.put(double.class, "DOUBLE PRECISION");
        TYPE_MAPPING.put(Float.class, "REAL");
        TYPE_MAPPING.put(float.class, "REAL");
        TYPE_MAPPING.put(BigDecimal.class, "NUMERIC");
        TYPE_MAPPING.put(UUID.class, "UUID");
        TYPE_MAPPING.put(LocalDate.class, "DATE");
        TYPE_MAPPING.put(LocalDateTime.class, "TIMESTAMP");
        TYPE_MAPPING.put(Instant.class, "TIMESTAMP WITH TIME ZONE");
        TYPE_MAPPING.put(byte[].class, "BYTEA");
        TYPE_MAPPING.put(Timestamp.class, "TIMESTAMP");
        TYPE_MAPPING.put(java.util.Date.class, "TIMESTAMP");
        TYPE_MAPPING.put(java.sql.Date.class, "DATE");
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
    public String getColumnType(Class<?> javaType, int length) {
        if (javaType == String.class || javaType.isEnum()) {
            return "VARCHAR(" + length + ")";
        }
        return TYPE_MAPPING.get(javaType);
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
    public void skipKeys(Connection connection, String table, String keyColumn, long greatest) throws SQLException {
        // Unlike the table, the column is not expected as it is written in SQL
        String column = keyColumn.startsWith("\"") ? keyColumn.replace("\"", "") : keyColumn.toLowerCase(Locale.ROOT);

        String sequence;
        try (PreparedStatement statement = connection.prepareStatement("SELECT pg_get_serial_sequence(?, ?)")) {
            statement.setString(1, table);
            statement.setString(2, column);
            try (ResultSet result = statement.executeQuery()) {
                sequence = result.next() ? result.getString(1) : null;
            }
        }
        if (sequence == null) {
            throw new SQLException("The column has no sequence. If it uses one by default, assign it with"
                    + " ALTER SEQUENCE ... OWNED BY " + table + "." + keyColumn);
        }

        String sql = "SELECT setval(?::regclass, GREATEST(?, (SELECT last_value FROM " + sequence + ")))";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, sequence);
            statement.setLong(2, greatest);
            statement.execute();
        }
    }

    @Override
    public PreparedStatement prepareReturningKey(Connection connection, String sql, String keyColumn)
            throws SQLException {
        // Naming the column would make the driver quote it, which breaks on mixed-case names
        return connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
    }
}
