package org.nazarius.VovkORM.sql.dialect;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkORM.sql.builder.Insert;

public class H2Dialect implements Dialect {
    private static final Map<Class<?>, String> TYPE_MAPPING = new HashMap<>();

    static {
        TYPE_MAPPING.put(Integer.class, "INT");
        TYPE_MAPPING.put(int.class, "INT");
        TYPE_MAPPING.put(Long.class, "BIGINT");
        TYPE_MAPPING.put(long.class, "BIGINT");
        TYPE_MAPPING.put(Boolean.class, "BOOLEAN");
        TYPE_MAPPING.put(boolean.class, "BOOLEAN");
        TYPE_MAPPING.put(String.class, "VARCHAR");
        TYPE_MAPPING.put(Short.class, "SMALLINT");
        TYPE_MAPPING.put(short.class, "SMALLINT");
        TYPE_MAPPING.put(Byte.class, "TINYINT");
        TYPE_MAPPING.put(byte.class, "TINYINT");
        TYPE_MAPPING.put(Double.class, "DOUBLE PRECISION");
        TYPE_MAPPING.put(double.class, "DOUBLE PRECISION");
        TYPE_MAPPING.put(Float.class, "REAL");
        TYPE_MAPPING.put(float.class, "REAL");
        TYPE_MAPPING.put(BigDecimal.class, "DECFLOAT");
        TYPE_MAPPING.put(UUID.class, "UUID");
        TYPE_MAPPING.put(LocalDate.class, "DATE");
        TYPE_MAPPING.put(LocalDateTime.class, "TIMESTAMP");
        TYPE_MAPPING.put(Instant.class, "TIMESTAMP WITH TIME ZONE");
        TYPE_MAPPING.put(byte[].class, "VARBINARY");
        TYPE_MAPPING.put(Timestamp.class, "TIMESTAMP");
        TYPE_MAPPING.put(java.util.Date.class, "TIMESTAMP");
        TYPE_MAPPING.put(java.sql.Date.class, "DATE");
    }

    @Override
    public String getIdentityColumnString() {
        return "IDENTITY";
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
        return TYPE_MAPPING.getOrDefault(javaType, "VARCHAR");
    }

    @Override
    public String getColumnType(Class<?> javaType, int length) {
        if (javaType == String.class || javaType.isEnum()) {
            return "VARCHAR(" + length + ")";
        }
        return TYPE_MAPPING.get(javaType);
    }

    @Override
    public void skipKeys(Connection connection, String table, String keyColumn, long greatest) throws SQLException {
        Long next = findNextKey(connection, table, keyColumn);
        if (next == null) {
            throw new SQLException("The column is not an identity column");
        }
        if (next <= greatest) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("ALTER TABLE " + table + " ALTER COLUMN " + keyColumn + " RESTART WITH "
                        + Math.addExact(greatest, 1));
            }
        }
    }

    private Long findNextKey(Connection connection, String table, String keyColumn) throws SQLException {
        String sql = "SELECT identity_base FROM information_schema.columns"
                + " WHERE table_schema = ? AND table_name = ? AND column_name = ?";
        try (Statement statement = connection.createStatement();
                ResultSet empty = statement.executeQuery("SELECT " + keyColumn + " FROM " + table + " WHERE 1 = 0");
                PreparedStatement query = connection.prepareStatement(sql)) {
            // The names as the database knows them, whatever schema and quotes they are written with in SQL
            ResultSetMetaData names = empty.getMetaData();
            query.setString(1, names.getSchemaName(1));
            query.setString(2, names.getTableName(1));
            query.setString(3, names.getColumnName(1));
            try (ResultSet result = query.executeQuery()) {
                return result.next() ? result.getObject(1, Long.class) : null;
            }
        }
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
}
