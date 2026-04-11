package org.nazarius.VovkDataCore.dsl;

import org.nazarius.VovkDataCore.utils.SortDirection;

public class Sort {
    private final String field;
    private final SortDirection direction;

    public Sort(String field, SortDirection direction) {
        this.field = field;
        this.direction = direction;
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
}
