package org.nazarius.VovkDataCore.dsl;

import java.math.BigDecimal;
import org.nazarius.VovkDataCore.dsl.Aggregate.Function;

/** What can be calculated for each group of a query. As in SQL, all of them except {@link #count()} ignore null. */
public final class Aggregates {
    private Aggregates() {}

    /** Number of entities */
    public static Aggregate<Long> count() {
        return new Aggregate<>(Function.COUNT, null, null);
    }

    /** Zero if there are no values */
    public static <T, R extends Number> Aggregate<BigDecimal> sum(Property<T, R> field) {
        return of(Function.SUM, field);
    }

    /** Zero if there are no values */
    public static Aggregate<BigDecimal> sum(String field) {
        return new Aggregate<>(Function.SUM, field, null);
    }

    /** Null if there are no values */
    public static <T, R extends Number> Aggregate<Double> avg(Property<T, R> field) {
        return of(Function.AVG, field);
    }

    /** Null if there are no values */
    public static Aggregate<Double> avg(String field) {
        return new Aggregate<>(Function.AVG, field, null);
    }

    /** Null if there are no values. An enum is ordered by name, which is how it is stored. */
    public static <T, R extends Comparable<? super R>> Aggregate<R> min(Property<T, R> field) {
        return of(Function.MIN, field);
    }

    /** Null if there are no values. An enum is ordered by name, which is how it is stored. */
    public static Aggregate<Object> min(String field) {
        return new Aggregate<>(Function.MIN, field, null);
    }

    /** Null if there are no values. An enum is ordered by name, which is how it is stored. */
    public static <T, R extends Comparable<? super R>> Aggregate<R> max(Property<T, R> field) {
        return of(Function.MAX, field);
    }

    /** Null if there are no values. An enum is ordered by name, which is how it is stored. */
    public static Aggregate<Object> max(String field) {
        return new Aggregate<>(Function.MAX, field, null);
    }

    private static <R> Aggregate<R> of(Function function, Property<?, ?> field) {
        PropertyColumn column = PropertyColumn.of(field);
        return new Aggregate<>(function, column.getName(), column.entity());
    }
}
