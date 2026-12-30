package org.nazarius.VovkORM.sql.builder;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkORM.sql.dialect.Dialect;

public class Insert implements SQLBuilder {
    private String table;
    private final List<Row> rows = new ArrayList<>();

    private Insert() {}

    public static Insert into(String table) {
        Insert insert = new Insert();
        insert.table = table;
        return insert;
    }

    public Insert values(Row... rows) {
        if (rows == null || rows.length == 0) {
            throw new IllegalArgumentException("At least one row must be provided for INSERT");
        }

        if (rows[0] == null || rows[0].values().isEmpty()) {
            throw new IllegalArgumentException("Insert row must not be null or empty");
        }

        Set<String> columns = rows[0].values().keySet();

        for (Row row : rows) {
            if (row == null || row.values().isEmpty()) {
                throw new IllegalArgumentException("Insert row must not be null or empty");
            }

            if (!columns.equals(row.values().keySet())) {
                throw new IllegalArgumentException("All INSERT rows must have the same column set and order");
            }

            this.rows.add(row);
        }
        return this;
    }

    public List<Row> getRows() {
        return this.rows;
    }

    public String getTable() {
        return this.table;
    }

    public boolean isBatch() {
        return rows.size() > 1;
    }

    @Override
    public String toSQL(Dialect dialect) {
        requireComplete();
        return dialect.getInsert(this);
    }

    @Override
    public SqlStatement toStatement(Dialect dialect) {
        requireComplete();
        List<Object> parameters = new ArrayList<>();
        String sql = dialect.getInsert(this, SqlStatement.placeholders(parameters));
        return new SqlStatement(sql, parameters);
    }

    private void requireComplete() {
        if (table == null || table.isBlank()) {
            throw new IllegalStateException("Table name must be specified for INSERT");
        }
        if (rows.isEmpty()) {
            throw new IllegalStateException("At least one row must be provided for INSERT");
        }
    }
}
