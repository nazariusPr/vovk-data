package org.nazarius.VovkDataCore.dsl;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Conditions of a query. A field is given either as a reference to its getter, such as {@code User::getAge}, which the
 * compiler checks, or as the name of its column. A relationship is compared with a related entity.
 */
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

    public static <T, R> Condition eq(Property<T, R> field, R value) {
        return compare(field, Operator.EQ, value);
    }

    public static <T, R> Condition ne(Property<T, R> field, R value) {
        return compare(field, Operator.NE, value);
    }

    public static <T, R extends Comparable<? super R>> Condition gt(Property<T, R> field, R value) {
        return compare(field, Operator.GT, value);
    }

    public static <T, R extends Comparable<? super R>> Condition gte(Property<T, R> field, R value) {
        return compare(field, Operator.GTE, value);
    }

    public static <T, R extends Comparable<? super R>> Condition lt(Property<T, R> field, R value) {
        return compare(field, Operator.LT, value);
    }

    public static <T, R extends Comparable<? super R>> Condition lte(Property<T, R> field, R value) {
        return compare(field, Operator.LTE, value);
    }

    public static <T> Condition like(Property<T, String> field, String pattern) {
        return compare(field, Operator.LIKE, pattern);
    }

    public static <T, R> Condition in(Property<T, R> field, Collection<? extends R> values) {
        PropertyColumn column = PropertyColumn.of(field);
        List<Object> columnValues = new ArrayList<>();
        values.forEach(value -> columnValues.add(column.toColumnValue(value)));
        return new SimpleCondition(column.getName(), Operator.IN, columnValues, column.entity());
    }

    public static <T, R> Condition isNull(Property<T, R> field) {
        return compare(field, Operator.IS_NULL, null);
    }

    public static <T, R> Condition isNotNull(Property<T, R> field) {
        return compare(field, Operator.IS_NOT_NULL, null);
    }

    private static Condition compare(Property<?, ?> field, Operator operator, Object value) {
        PropertyColumn column = PropertyColumn.of(field);
        return new SimpleCondition(column.getName(), operator, column.toColumnValue(value), column.entity());
    }

    public static Condition and(Condition... conditions) {
        return CompositeCondition.and(conditions);
    }

    public static Condition or(Condition... conditions) {
        return CompositeCondition.or(conditions);
    }
}
