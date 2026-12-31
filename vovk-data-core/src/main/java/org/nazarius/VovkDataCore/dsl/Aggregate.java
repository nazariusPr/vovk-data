package org.nazarius.VovkDataCore.dsl;

import java.util.Locale;
import java.util.Objects;

/**
 * A value calculated from several entities, see {@link Aggregates}. Two aggregates are equal if they calculate the same.
 *
 * @param <R> type of the result
 */
public final class Aggregate<R> {

    public enum Function {
        COUNT,
        SUM,
        AVG,
        MIN,
        MAX
    }

    private final Function function;
    private final String field;
    private final Class<?> entity;

    Aggregate(Function function, String field, Class<?> entity) {
        this.function = function;
        this.field = field;
        this.entity = entity;
    }

    public Function getFunction() {
        return function;
    }

    /** Name of the column, or null for {@link Function#COUNT} */
    public String getField() {
        return field;
    }

    /** The entity that the field was taken from, or null if it was given by name */
    Class<?> getEntity() {
        return entity;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Aggregate<?> aggregate
                && function == aggregate.function
                && Objects.equals(normalized(field), normalized(aggregate.field));
    }

    @Override
    public int hashCode() {
        return Objects.hash(function, normalized(field));
    }

    @Override
    public String toString() {
        return function.name().toLowerCase(Locale.ROOT) + "(" + (field == null ? "" : field) + ")";
    }

    private static String normalized(String field) {
        return field == null ? null : field.toLowerCase(Locale.ROOT);
    }
}
