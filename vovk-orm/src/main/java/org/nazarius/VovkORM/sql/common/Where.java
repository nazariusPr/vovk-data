package org.nazarius.VovkORM.sql.common;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;

public class Where {
    // SQL text (String) interleaved with the values (Value) used in it
    private final List<Object> parts = new ArrayList<>();
    private String currentColumn;

    private record Value(Object value) {}

    private Where() {}

    /** The expression is inserted as is, so it must never contain untrusted input. */
    public static Where raw(String expression) {
        Where where = new Where();
        where.parts.add(requireExpression(expression));
        return where;
    }

    /** Like {@link #raw(String)}, with each '?' in the expression bound to the next parameter. */
    public static Where raw(String expression, List<?> parameters) {
        String[] texts = requireExpression(expression).split("\\?", -1);
        if (texts.length - 1 != parameters.size()) {
            throw new IllegalArgumentException("Number of parameters does not match the placeholders: " + expression);
        }

        Where where = new Where();
        for (int i = 0; i < texts.length; i++) {
            where.parts.add(texts[i]);
            if (i < parameters.size()) {
                where.parts.add(new Value(parameters.get(i)));
            }
        }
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
        parts.add(" AND");
        currentColumn = column;
        return this;
    }

    public Where or(String column) {
        parts.add(" OR");
        currentColumn = column;
        return this;
    }

    /** Renders the clause, turning every value into text with the given function. */
    public String render(Function<Object, String> values) {
        StringBuilder sql = new StringBuilder("WHERE ");
        for (Object part : parts) {
            sql.append(part instanceof Value bound ? values.apply(bound.value()) : part);
        }
        return sql.toString();
    }

    public String build() {
        return render(Where::formatValueLiteral);
    }

    @Override
    public String toString() {
        return build();
    }

    private static String requireExpression(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("WHERE expression must not be null or blank");
        }
        return expression.trim();
    }

    private void appendCondition(String operator, Object value) {
        if (!parts.isEmpty()) {
            parts.add(" ");
        }

        parts.add(currentColumn + " " + operator + " ");
        parts.add(new Value(value));
    }

    private void appendInCondition(String operator, Collection<?> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Values for " + operator + " must not be null or empty");
        }

        if (!parts.isEmpty()) {
            parts.add(" ");
        }

        parts.add(currentColumn + " " + operator + " (");

        boolean first = true;
        for (Object value : values) {
            if (!first) {
                parts.add(", ");
            }

            parts.add(new Value(value));
            first = false;
        }

        parts.add(")");
    }
}
