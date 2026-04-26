package org.nazarius.VovkORM.sql.common;

import java.util.Collection;

public class Where {
    private final StringBuilder clause = new StringBuilder();
    private String rawExpression;
    private String currentColumn;

    private Where() {}

    public static Where raw(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("WHERE expression must not be null or blank");
        }
        Where where = new Where();
        where.rawExpression = expression.trim();
        return where;
    }

    public static String formatValueLiteral(Object value) {
        if (value == null) {
            return "NULL";
        } else if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        } else {
            return "'" + value.toString().replace("'", "''") + "'";
        }
    }

    public static Where column(String column) {
        Where where = new Where();
        where.currentColumn = column;
        return where;
    }

    public Where eq(Object value) {
        appendCondition("=", value);
        return this;
    }

    public Where ne(Object value) {
        appendCondition("<>", value);
        return this;
    }

    public Where gt(Object value) {
        appendCondition(">", value);
        return this;
    }

    public Where gte(Object value) {
        appendCondition(">=", value);
        return this;
    }

    public Where lt(Object value) {
        appendCondition("<", value);
        return this;
    }

    public Where lte(Object value) {
        appendCondition("<=", value);
        return this;
    }

    public Where like(String value) {
        appendCondition("LIKE", value);
        return this;
    }

    public Where notLike(String value) {
        appendCondition("NOT LIKE", value);
        return this;
    }

    public Where isNull() {
        appendCondition("IS", null);
        return this;
    }

    public Where isNotNull() {
        appendCondition("IS NOT", null);
        return this;
    }

    public Where in(Collection<?> values) {
        appendInCondition("IN", values);
        return this;
    }

    public Where notIn(Collection<?> values) {
        appendInCondition("NOT IN", values);
        return this;
    }

    public Where and(String column) {
        clause.append(" AND");
        currentColumn = column;
        return this;
    }

    public Where or(String column) {
        clause.append(" OR");
        currentColumn = column;
        return this;
    }

    public String build() {
        if (rawExpression != null) {
            return "WHERE " + rawExpression;
        }
        return "WHERE " + clause;
    }

    @Override
    public String toString() {
        return build();
    }

    private void appendCondition(String operator, Object value) {
        if (!clause.isEmpty()) {
            clause.append(" ");
        }

        clause.append(currentColumn).append(" ").append(operator).append(" ").append(formatValue(value));
    }

    private void appendInCondition(String operator, Collection<?> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Values for " + operator + " must not be null or empty");
        }

        if (!clause.isEmpty()) {
            clause.append(" ");
        }

        clause.append(currentColumn).append(" ").append(operator).append(" (");

        boolean first = true;
        for (Object value : values) {
            if (!first) {
                clause.append(", ");
            }

            clause.append(formatValue(value));
            first = false;
        }

        clause.append(")");
    }

    private String formatValue(Object value) {
        return formatValueLiteral(value);
    }
}
