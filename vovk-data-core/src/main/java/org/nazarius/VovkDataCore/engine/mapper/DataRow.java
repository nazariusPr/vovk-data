package org.nazarius.VovkDataCore.engine.mapper;

import java.util.LinkedHashMap;
import org.nazarius.VovkDataCore.api.Row;

public class DataRow implements Row {
    private final LinkedHashMap<String, Object> values;

    public DataRow() {
        this.values = new LinkedHashMap<>();
    }

    public DataRow(LinkedHashMap<String, Object> values) {
        this.values = values;
    }

    public static DataRow row() {
        return new DataRow();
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
