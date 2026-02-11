package org.nazarius.VovkDataCore.api;

import java.util.LinkedHashMap;
import java.util.Optional;

public interface Row {

    Row put(String column, Object value);

    Object get(String columnName);

    LinkedHashMap<String, Object> values();

    default Object get(int index) {
        throw new UnsupportedOperationException("Index-based access is not supported by this Row implementation");
    }

    default boolean isNull(String column) {
        return get(column) == null;
    }

    default boolean isNotNull(String column) {
        return get(column) != null;
    }

    default boolean contains(String column) {
        return values().containsKey(column);
    }

    default String getString(String column) {
        Object value = get(column);
        return value != null ? value.toString() : null;
    }

    default Integer getInt(String column) {
        Object value = get(column);
        return value instanceof Number n ? n.intValue() : null;
    }

    default Long getLong(String column) {
        Object value = get(column);
        return value instanceof Number n ? n.longValue() : null;
    }

    default Double getDouble(String column) {
        Object value = get(column);
        return value instanceof Number n ? n.doubleValue() : null;
    }

    default Boolean getBoolean(String column) {
        Object value = get(column);
        return value instanceof Boolean b ? b : null;
    }

    default Optional<Object> getOptional(String column) {
        return Optional.ofNullable(get(column));
    }

    default Optional<String> getOptionalString(String column) {
        return Optional.ofNullable(getString(column));
    }
}
