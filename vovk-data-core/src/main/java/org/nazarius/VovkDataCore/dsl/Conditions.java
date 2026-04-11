package org.nazarius.VovkDataCore.dsl;

import java.util.Collection;

public final class Conditions {

    private Conditions() {}

    public static Condition eq(String field, Object value) {
        return new SimpleCondition(field, Operator.EQ, value);
    }

    public static Condition ne(String field, Object value) {
        return new SimpleCondition(field, Operator.NE, value);
    }

    public static Condition gt(String field, Object value) {
        return new SimpleCondition(field, Operator.GT, value);
    }

    public static Condition gte(String field, Object value) {
        return new SimpleCondition(field, Operator.GTE, value);
    }

    public static Condition lt(String field, Object value) {
        return new SimpleCondition(field, Operator.LT, value);
    }

    public static Condition lte(String field, Object value) {
        return new SimpleCondition(field, Operator.LTE, value);
    }

    public static Condition like(String field, String pattern) {
        return new SimpleCondition(field, Operator.LIKE, pattern);
    }

    public static Condition in(String field, Collection<?> values) {
        return new SimpleCondition(field, Operator.IN, values);
    }

    public static Condition isNull(String field) {
        return new SimpleCondition(field, Operator.IS_NULL, null);
    }

    public static Condition isNotNull(String field) {
        return new SimpleCondition(field, Operator.IS_NOT_NULL, null);
    }

    public static Condition and(Condition... conditions) {
        return CompositeCondition.and(conditions);
    }

    public static Condition or(Condition... conditions) {
        return CompositeCondition.or(conditions);
    }
}
