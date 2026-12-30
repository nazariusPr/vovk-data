package org.nazarius.VovkDataCore.dsl;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.utils.GeneralUtils;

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
            Object field = row.get(simpleCondition.getField());
            Object value = simpleCondition.getValue();
            Operator operator = simpleCondition.getOperator();

            if (operator == Operator.IS_NULL) {
                return field == null;
            }
            if (operator == Operator.IS_NOT_NULL) {
                return field != null;
            }
            // As in SQL, NULL is neither equal, unequal nor ordered relative to anything
            if (field == null || value == null) {
                return false;
            }

            return switch (operator) {
                case EQ -> equals(field, value);
                case NE -> !equals(field, value);

                case GT -> compare(field, value) > 0;
                case GTE -> compare(field, value) >= 0;
                case LT -> compare(field, value) < 0;
                case LTE -> compare(field, value) <= 0;

                case LIKE -> field.toString().matches(value.toString().replace("%", ".*"));

                case IN -> value instanceof Collection<?> col
                        && col.stream().anyMatch(element -> element != null && equals(field, element));

                case IS_NULL, IS_NOT_NULL -> throw new IllegalStateException("Handled above: " + operator);
            };
        };
    }

    private static boolean equals(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return compareNumbers(x, y) == 0;
        }
        return Objects.equals(a, coerce(b, a));
    }

    @SuppressWarnings("unchecked")
    private static int compare(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return compareNumbers(x, y);
        }
        return ((Comparable<Object>) a).compareTo(coerce(b, a));
    }

    private static int compareNumbers(Number a, Number b) {
        if (!Double.isFinite(a.doubleValue()) || !Double.isFinite(b.doubleValue())) {
            return Double.compare(a.doubleValue(), b.doubleValue());
        }
        return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString()));
    }

    // Brings a condition value to the type of the stored field, the way a database would
    private static Object coerce(Object value, Object field) {
        if (field instanceof String && (value instanceof UUID || value instanceof Enum<?>)) {
            return value.toString();
        }
        if (field == null || field instanceof String || !(value instanceof String)) {
            return value;
        }
        Class<?> type = field instanceof Enum<?> e ? e.getDeclaringClass() : field.getClass();
        try {
            Object converted = GeneralUtils.convertValue(value, type);
            return converted != null ? converted : value;
        } catch (IllegalArgumentException | DateTimeException e) {
            return value;
        }
    }
}
