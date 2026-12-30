package org.nazarius.VovkDataCore.metadata;

import org.nazarius.VovkDataCore.enums.GenerationType;

/** One column of a composite primary key; its field belongs to the key class, not to the entity */
public class KeyPartMetadata extends ColumnMetadata {
    private final CompositeKeyMetadata key;

    KeyPartMetadata(ColumnMetadata column, CompositeKeyMetadata key) {
        super(
                column.getColumnName(),
                false,
                false,
                column.getLength(),
                true,
                GenerationType.MANUAL,
                column.getValidationMetadata(),
                column.getField());
        this.key = key;
    }

    public CompositeKeyMetadata getKey() {
        return key;
    }

    @Override
    public Object getValue(Object entity) {
        Object value = key.getStoredValue(entity);
        return value == null ? null : getValueIn(value);
    }

    Object getValueIn(Object keyValue) {
        try {
            return getField().get(keyValue);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Failed to access field " + getField().getName(), e);
        }
    }
}
