package org.nazarius.VovkDataCore.engine.mapper;

import java.util.LinkedHashMap;
import org.nazarius.VovkDataCore.api.Row;

public class DataRow implements Row {
    private final Object id;
    private final LinkedHashMap<String, Object> values;

    public DataRow(Object id) {
        this.id = id;
        this.values = new LinkedHashMap<>();
    }

    public DataRow(Object id, LinkedHashMap<String, Object> values) {
        this.id = id;
        this.values = values;
    }

    @Override
    public Row put(String column, Object value) {
        values.put(column, value);
        return this;
    }

    @Override
    public Object get(String columnName) {
        return values.get(columnName);
    }

    @Override
    public Object getId() {
        return id;
    }

    @Override
    public Object get(int index) {
        if (index < 0 || index >= values.size()) {
            throw new IndexOutOfBoundsException("Index: " + index);
        }
        return values.values().toArray()[index];
    }

    @Override
    public LinkedHashMap<String, Object> values() {
        return values;
    }
}
