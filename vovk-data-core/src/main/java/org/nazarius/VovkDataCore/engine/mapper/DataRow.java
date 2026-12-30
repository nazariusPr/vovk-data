package org.nazarius.VovkDataCore.engine.mapper;

import java.util.LinkedHashMap;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public class DataRow implements Row {
    private final Object id;
    private final LinkedHashMap<String, Object> values;

    public DataRow(Object id, LinkedHashMap<String, Object> values) {
        this.id = id;
        this.values = values;
    }

    /** A row whose ID is taken from its values; it is null if they do not include the whole primary key */
    public static DataRow of(TableMetadata<?> metadata, LinkedHashMap<String, Object> values) {
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        DataRow row = new DataRow(null, values);
        return primaryKey == null ? row : new DataRow(primaryKey.read(row), values);
    }

    @Override
    public Row put(String column, Object value) {
        values.put(column, value);
        return this;
    }

    @Override
    public Object get(String columnName) {
        String key = findKey(columnName);
        return key == null ? null : values.get(key);
    }

    @Override
    public boolean contains(String column) {
        return findKey(column) != null;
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

    // Exact match wins; otherwise fall back to a case-insensitive match
    private String findKey(String columnName) {
        if (values.containsKey(columnName)) {
            return columnName;
        }
        for (String key : values.keySet()) {
            if (key.equalsIgnoreCase(columnName)) {
                return key;
            }
        }
        return null;
    }
}
