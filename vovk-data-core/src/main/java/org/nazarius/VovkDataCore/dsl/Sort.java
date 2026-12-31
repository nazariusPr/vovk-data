package org.nazarius.VovkDataCore.dsl;

import org.nazarius.VovkDataCore.utils.SortDirection;

public class Sort {
    private final String field;
    private final SortDirection direction;
    private final Class<?> entity;

    public Sort(String field, SortDirection direction) {
        this(field, direction, null);
    }

    private Sort(String field, SortDirection direction, Class<?> entity) {
        this.field = field;
        this.direction = direction;
        this.entity = entity;
    }

    private static Sort of(Property<?, ?> field, SortDirection direction) {
        PropertyColumn column = PropertyColumn.of(field);
        return new Sort(column.getName(), direction, column.entity());
    }

    /** @param field for example {@code User::getAge} */
    public static <T, R> Sort asc(Property<T, R> field) {
        return of(field, SortDirection.ASC);
    }

    /** @param field for example {@code User::getAge} */
    public static <T, R> Sort desc(Property<T, R> field) {
        return of(field, SortDirection.DESC);
    }

    public static Sort asc(String field) {
        return new Sort(field, SortDirection.ASC);
    }

    public static Sort desc(String field) {
        return new Sort(field, SortDirection.DESC);
    }

    public String getField() {
        return field;
    }

    public SortDirection getDirection() {
        return direction;
    }

    /** The entity that the field was taken from, or null if it was given by name */
    Class<?> getEntity() {
        return entity;
    }
}
