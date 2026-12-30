package org.nazarius.VovkORM.sql.builder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;

public class Delete implements SQLBuilder {
    private String table;
    private Where where;

    private Delete() {}

    public String getTable() {
        return table;
    }

    public static Delete delete() {
        return new Delete();
    }

    public Delete from(String table) {
        this.table = table;
        return this;
    }

    public Delete where(Where where) {
        this.where = where;
        return this;
    }

    @Override
    public String toSQL(Dialect dialect) {
        return render(dialect::getLiteral);
    }

    @Override
    public SqlStatement toStatement(Dialect dialect) {
        List<Object> parameters = new ArrayList<>();
        String sql = render(SqlStatement.placeholders(parameters));
        return new SqlStatement(sql, parameters);
    }

    private String render(Function<Object, String> values) {
        if (table == null || table.isBlank()) {
            throw new IllegalStateException("Table name must be specified for DELETE");
        }

        StringBuilder sb = new StringBuilder("DELETE FROM ");
        sb.append(table);

        if (where != null) {
            sb.append(" ").append(where.render(values));
        }

        return sb.toString();
    }
}
