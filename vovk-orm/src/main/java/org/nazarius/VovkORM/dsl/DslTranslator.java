package org.nazarius.VovkORM.dsl;

import java.util.Collection;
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

    public static String toWhereExpression(Condition condition, TableMetadata<?> metadata) {
        if (condition == null) {
            return null;
        }
        return render(condition, metadata);
    }

    public static Where toWhere(Condition condition, TableMetadata<?> metadata) {
        String expr = toWhereExpression(condition, metadata);
        if (expr == null || expr.isBlank()) {
            return null;
        }
        return Where.raw(expr);
    }

    private static String render(Condition condition, TableMetadata<?> metadata) {
        if (condition instanceof SimpleCondition) {
            return simple((SimpleCondition) condition, metadata);
        }
        if (condition instanceof CompositeCondition) {
            return composite((CompositeCondition) condition, metadata);
        }
        throw new IllegalArgumentException("Unsupported condition: " + condition);
    }

    private static String simple(SimpleCondition simpleCondition, TableMetadata<?> metadata) {
        String col = resolveColumn(simpleCondition.getField(), metadata);
        return switch (simpleCondition.getOperator()) {
            case EQ -> col + " = " + Where.formatValueLiteral(simpleCondition.getValue());
            case NE -> col + " <> " + Where.formatValueLiteral(simpleCondition.getValue());
            case GT -> col + " > " + Where.formatValueLiteral(simpleCondition.getValue());
            case GTE -> col + " >= " + Where.formatValueLiteral(simpleCondition.getValue());
            case LT -> col + " < " + Where.formatValueLiteral(simpleCondition.getValue());
            case LTE -> col + " <= " + Where.formatValueLiteral(simpleCondition.getValue());
            case LIKE -> col + " LIKE " + Where.formatValueLiteral(simpleCondition.getValue());
            case IN -> inClause(col, simpleCondition.getValue());
            case IS_NULL -> col + " IS NULL";
            case IS_NOT_NULL -> col + " IS NOT NULL";
        };
    }

    private static String inClause(String column, Object value) {
        if (!(value instanceof Collection<?> collection)) {
            throw new IllegalArgumentException("IN requires a non-null collection value");
        }
        if (collection.isEmpty()) {
            throw new IllegalArgumentException("IN list must not be empty");
        }
        StringJoiner j = new StringJoiner(", ");
        for (Object object : collection) {
            j.add(Where.formatValueLiteral(object));
        }
        return column + " IN (" + j + ")";
    }

    private static String composite(CompositeCondition condition, TableMetadata<?> metadata) {
        var parts = condition.getConditions();
        if (parts == null || parts.isEmpty()) {
            return "1=1";
        }
        if (condition.getType() == Type.AND) {
            return parts.stream()
                    .map(p -> {
                        String rawSql = render(p, metadata);
                        if (p instanceof CompositeCondition cc && cc.getType() == Type.OR) {
                            return "(" + rawSql + ")";
                        }
                        return rawSql;
                    })
                    .collect(Collectors.joining(" AND "));
        }
        return parts.stream()
                .map(p -> {
                    String rawSql = render(p, metadata);
                    if (p instanceof CompositeCondition cc && cc.getType() == Type.AND) {
                        return "(" + rawSql + ")";
                    }
                    return rawSql;
                })
                .collect(Collectors.joining(" OR "));
    }
}
