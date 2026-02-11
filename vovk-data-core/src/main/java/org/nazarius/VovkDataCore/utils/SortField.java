package org.nazarius.VovkDataCore.utils;

public class SortField {
    private final String field;
    private final org.nazarius.VovkDataCore.utils.SortDirection direction;

    public SortField(String field, org.nazarius.VovkDataCore.utils.SortDirection direction) {
        this.field = field;
        this.direction = direction;
    }

    public String getField() {
        return field;
    }

    public org.nazarius.VovkDataCore.utils.SortDirection getDirection() {
        return direction;
    }

    @Override
    public String toString() {
        return field + " " + direction;
    }
}
