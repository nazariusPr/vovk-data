package org.nazarius.VovkORM.dsl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.dsl.CompositeCondition;
import org.nazarius.VovkDataCore.dsl.CompositeCondition.Type;
import org.nazarius.VovkDataCore.dsl.Condition;
import org.nazarius.VovkDataCore.dsl.SimpleCondition;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.sql.common.Where;

public final class DslTranslator {

    private DslTranslator() {}

    public static String resolveColumn(String columnName, TableMetadata<?> metadata) {
        ColumnMetadata col = metadata.getColumnMetadata(columnName);

        if (col == null) {
            throw new IllegalArgumentException("Unknown field for "
                    + metadata.getClazz().getName()
                    + ": "
                    + columnName
                    + " (use Java @Column field name keys from the entity).");
        }
        return col.getColumnName();
    }

    /** The condition as SQL with inlined literals, for inspection. Execution goes through {@link #toWhere}. */
    public static String toWhereExpression(Condition condition, TableMetadata<?> metadata) {
        Where where = toWhere(condition, metadata);
        return where == null ? null : where.build().substring("WHERE ".length());
    }

    public static Where toWhere(Condition condition, TableMetadata<?> metadata) {
        if (condition == null) {
            return null;
        }
        List<Object> parameters = new ArrayList<>();
        String expression = render(condition, metadata, parameters);
        return Where.raw(expression, parameters);
    }

    private static String render(Condition condition, TableMetadata<?> metadata, List<Object> parameters) {
        if (condition instanceof SimpleCondition) {
            return simple((SimpleCondition) condition, metadata, parameters);
        }
        if (condition instanceof CompositeCondition) {
            return composite((CompositeCondition) condition, metadata, parameters);
        }
        throw new IllegalArgumentException("Unsupported condition: " + condition);
    }

    private static String simple(SimpleCondition simpleCondition, TableMetadata<?> metadata, List<Object> parameters) {
        String col = resolveColumn(simpleCondition.getField(), metadata);
        Object value = simpleCondition.getValue();
        return switch (simpleCondition.getOperator()) {
            case EQ -> col + " = " + placeholder(value, parameters);
            case NE -> col + " <> " + placeholder(value, parameters);
            case GT -> col + " > " + placeholder(value, parameters);
            case GTE -> col + " >= " + placeholder(value, parameters);
            case LT -> col + " < " + placeholder(value, parameters);
            case LTE -> col + " <= " + placeholder(value, parameters);
            case LIKE -> col + " LIKE " + placeholder(value, parameters);
            case IN -> inClause(col, value, parameters);
            case IS_NULL -> col + " IS NULL";
            case IS_NOT_NULL -> col + " IS NOT NULL";
        };
    }

    private static String placeholder(Object value, List<Object> parameters) {
        parameters.add(value);
        return "?";
    }

    private static String inClause(String column, Object value, List<Object> parameters) {
        if (!(value instanceof Collection<?> collection)) {
            throw new IllegalArgumentException("IN requires a non-null collection value");
        }
        if (collection.isEmpty()) {
            throw new IllegalArgumentException("IN list must not be empty");
        }
        StringJoiner j = new StringJoiner(", ");
        for (Object object : collection) {
            j.add(placeholder(object, parameters));
        }
        return column + " IN (" + j + ")";
    }

    private static String composite(CompositeCondition condition, TableMetadata<?> metadata, List<Object> parameters) {
        var parts = condition.getConditions();
        if (parts == null || parts.isEmpty()) {
            return "1=1";
        }
        if (condition.getType() == Type.AND) {
            return parts.stream()
                    .map(p -> {
                        String rawSql = render(p, metadata, parameters);
                        if (p instanceof CompositeCondition cc && cc.getType() == Type.OR) {
                            return "(" + rawSql + ")";
                        }
                        return rawSql;
                    })
                    .collect(Collectors.joining(" AND "));
        }
        return parts.stream()
                .map(p -> {
                    String rawSql = render(p, metadata, parameters);
                    if (p instanceof CompositeCondition cc && cc.getType() == Type.AND) {
                        return "(" + rawSql + ")";
                    }
                    return rawSql;
                })
                .collect(Collectors.joining(" OR "));
    }
}
