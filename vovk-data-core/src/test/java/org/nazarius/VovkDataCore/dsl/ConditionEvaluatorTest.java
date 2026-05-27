package org.nazarius.VovkDataCore.dsl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;

class ConditionEvaluatorTest {

    private static Row row(Object... keyValues) {
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            values.put((String) keyValues[i], keyValues[i + 1]);
        }
        return new DataRow(null, values);
    }

    @Test
    void nullConditionMatchesAllRows() {
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(null);
        assertTrue(predicate.test(row("id", 1)));
    }

    @Test
    void eqAndNe() {
        Predicate<Row> eq = ConditionEvaluator.toPredicate(new SimpleCondition("status", Operator.EQ, "active"));
        Predicate<Row> ne = ConditionEvaluator.toPredicate(new SimpleCondition("status", Operator.NE, "active"));

        Row active = row("status", "active");
        Row pending = row("status", "pending");

        assertTrue(eq.test(active));
        assertFalse(eq.test(pending));
        assertFalse(ne.test(active));
        assertTrue(ne.test(pending));
    }

    @Test
    void comparisonOperators() {
        Row row = row("age", 30);

        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("age", Operator.GT, 18))
                .test(row));
        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("age", Operator.GTE, 30))
                .test(row));
        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("age", Operator.LT, 40))
                .test(row));
        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("age", Operator.LTE, 30))
                .test(row));
    }

    @Test
    void likeOperator() {
        Predicate<Row> predicate =
                ConditionEvaluator.toPredicate(new SimpleCondition("name", Operator.LIKE, "%ohn%"));

        assertTrue(predicate.test(row("name", "John")));
        assertFalse(predicate.test(row("name", "Jane")));
    }

    @Test
    void inOperator() {
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(
                new SimpleCondition("country", Operator.IN, List.of("USA", "UK")));

        assertTrue(predicate.test(row("country", "USA")));
        assertFalse(predicate.test(row("country", "DE")));
    }

    @Test
    void nullChecks() {
        Row withNull = row("note", null);
        Row withValue = row("note", "x");

        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("note", Operator.IS_NULL, null))
                .test(withNull));
        assertTrue(ConditionEvaluator.toPredicate(new SimpleCondition("note", Operator.IS_NOT_NULL, null))
                .test(withValue));
    }

    @Test
    void compositeAnd() {
        Condition condition = CompositeCondition.and(
                new SimpleCondition("age", Operator.GTE, 18),
                new SimpleCondition("country", Operator.EQ, "USA"));

        Predicate<Row> predicate = ConditionEvaluator.toPredicate(condition);

        assertTrue(predicate.test(row("age", 21, "country", "USA")));
        assertFalse(predicate.test(row("age", 16, "country", "USA")));
        assertFalse(predicate.test(row("age", 21, "country", "UK")));
    }

    @Test
    void compositeOr() {
        Condition condition = CompositeCondition.or(
                new SimpleCondition("vip", Operator.EQ, true),
                new SimpleCondition("country", Operator.EQ, "USA"));

        Predicate<Row> predicate = ConditionEvaluator.toPredicate(condition);

        assertTrue(predicate.test(row("vip", true, "country", "DE")));
        assertTrue(predicate.test(row("vip", false, "country", "USA")));
        assertFalse(predicate.test(row("vip", false, "country", "DE")));
    }

    @Test
    void compareNullValuesThrows() {
        Predicate<Row> predicate =
                ConditionEvaluator.toPredicate(new SimpleCondition("age", Operator.GT, 18));

        assertThrows(IllegalArgumentException.class, () -> predicate.test(row("age", null)));
    }
}
