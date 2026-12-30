package org.nazarius.VovkDataCore.metadata;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.GeneralUtils.defaultIfPrimitive;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;

/** A primary key of several columns. Its value is an object of the key class. */
public class CompositeKeyMetadata extends ColumnMetadata {
    private final List<KeyPartMetadata> parts;

    /** @param columns the columns of the key class, in the order of its fields */
    public CompositeKeyMetadata(Field field, List<ColumnMetadata> columns) {
        super(
                columns.stream().map(ColumnMetadata::getColumnName).collect(Collectors.joining(", ")),
                false,
                true,
                255,
                true,
                GenerationType.MANUAL,
                null,
                field);
        this.parts = columns.stream()
                .map(column -> new KeyPartMetadata(column, this))
                .toList();
    }

    @Override
    public List<KeyPartMetadata> getParts() {
        return parts;
    }

    @Override
    public String getColumnName() {
        throw new UnsupportedOperationException(
                "The primary key " + getField().getDeclaringClass().getSimpleName() + "."
                        + getField().getName() + " has several columns, use getColumnNames()");
    }

    /** The key of an entity, as a copy: a key that is changed later must not change where the entity is stored */
    @Override
    public Object getValue(Object entity) {
        Object key = getStoredValue(entity);
        return key == null || getType().isRecord() ? key : create(split(key));
    }

    Object getStoredValue(Object entity) {
        return super.getValue(entity);
    }

    /** Null if any part is missing */
    @Override
    public Object read(Row row) {
        List<Object> values = new ArrayList<>();
        for (KeyPartMetadata part : parts) {
            Object value = part.read(row);
            if (value == null) {
                return null;
            }
            values.add(value);
        }
        return create(values);
    }

    @Override
    public List<Object> split(Object key) {
        if (!getType().isInstance(key)) {
            throw new IllegalArgumentException(
                    "Expected a primary key of type " + getType().getSimpleName() + ", but got: " + key);
        }

        List<Object> values = new ArrayList<>();
        parts.forEach(part -> values.add(part.getValueIn(key)));
        return values;
    }

    /** Names of the parts that are not set in a key */
    public List<String> getMissingParts(Object key) {
        return parts.stream()
                .filter(part -> part.getValueIn(key) == null)
                .map(part -> part.getField().getName())
                .toList();
    }

    /** A copy of a key, which may be null, with another value for one part */
    public Object with(Object key, KeyPartMetadata part, Object value) {
        List<Object> values = key == null ? new ArrayList<>(Arrays.asList(new Object[parts.size()])) : split(key);
        values.set(parts.indexOf(part), convertValue(value, part.getType()));
        return create(values);
    }

    private Object create(List<Object> values) {
        try {
            if (getType().isRecord()) {
                return createRecord(values);
            }

            Constructor<?> constructor = getType().getDeclaredConstructor();
            constructor.setAccessible(true);
            Object key = constructor.newInstance();
            for (int i = 0; i < values.size(); i++) {
                Field field = parts.get(i).getField();
                field.set(key, defaultIfPrimitive(values.get(i), field.getType()));
            }
            return key;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "Failed to create a primary key of type " + getType().getSimpleName(), e);
        }
    }

    private Object createRecord(List<Object> values) throws ReflectiveOperationException {
        RecordComponent[] components = getType().getRecordComponents();
        Class<?>[] types = new Class<?>[components.length];
        Object[] arguments = new Object[components.length];

        for (int i = 0; i < components.length; i++) {
            types[i] = components[i].getType();
            for (int j = 0; j < values.size(); j++) {
                if (parts.get(j).getField().getName().equals(components[i].getName())) {
                    arguments[i] = values.get(j);
                }
            }
            arguments[i] = defaultIfPrimitive(arguments[i], types[i]);
        }

        Constructor<?> constructor = getType().getDeclaredConstructor(types);
        constructor.setAccessible(true);
        return constructor.newInstance(arguments);
    }
}
