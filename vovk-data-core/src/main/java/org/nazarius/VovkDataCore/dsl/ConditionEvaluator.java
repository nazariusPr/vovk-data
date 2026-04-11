package org.nazarius.VovkDataCore.dsl;

import java.util.Collection;
import java.util.Objects;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.Row;

public class ConditionEvaluator {

    public static Predicate<Row> toPredicate(Condition condition) {
        return switch (condition) {
            case null -> row -> true;
            case SimpleCondition simpleCondition -> buildSimplePredicate(simpleCondition);
            case CompositeCondition compositeCondition -> buildCompositePredicate(compositeCondition);
            default -> throw new IllegalArgumentException("Unknown condition type: " + condition);
        };
    }

    private static Predicate<Row> buildCompositePredicate(CompositeCondition compositeCondition) {
        Predicate<Row> result =
                compositeCondition.getType() == CompositeCondition.Type.AND ? row -> true : row -> false;

        for (Condition c : compositeCondition.getConditions()) {
            Predicate<Row> predicate = toPredicate(c);

            result = (compositeCondition.getType() == CompositeCondition.Type.AND)
                    ? result.and(predicate)
                    : result.or(predicate);
        }

        return result;
    }

    private static Predicate<Row> buildSimplePredicate(SimpleCondition simpleCondition) {
        return row -> {
            Object fieldValue = row.get(simpleCondition.getField());
            Object value = simpleCondition.getValue();

            return switch (simpleCondition.getOperator()) {
                case EQ -> equals(fieldValue, value);
                case NE -> !equals(fieldValue, value);

                case GT -> compare(fieldValue, value) > 0;
                case GTE -> compare(fieldValue, value) >= 0;
                case LT -> compare(fieldValue, value) < 0;
                case LTE -> compare(fieldValue, value) <= 0;

                case LIKE -> fieldValue != null
                        && fieldValue.toString().matches(value.toString().replace("%", ".*"));

                case IN -> value instanceof Collection<?> col && col.contains(fieldValue);

                case IS_NULL -> fieldValue == null;
                case IS_NOT_NULL -> fieldValue != null;
            };
        };
    }

    private static boolean equals(Object a, Object b) {
        return Objects.equals(a, b);
    }

    @SuppressWarnings("unchecked")
    private static int compare(Object a, Object b) {
        if (a == null || b == null) {
            throw new IllegalArgumentException("Cannot compare null values");
        }
        return ((Comparable<Object>) a).compareTo(b);
    }
}
