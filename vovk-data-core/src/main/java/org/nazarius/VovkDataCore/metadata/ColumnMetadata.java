package org.nazarius.VovkDataCore.metadata;

import java.lang.reflect.Field;
import org.nazarius.VovkDataCore.enums.GenerationType;

public class ColumnMetadata {
    private final String columnName;
    private final boolean nullable;
    private final boolean unique;
    private final int length;
    private final boolean primaryKey;
    private final GenerationType generationType;
    private final ValidationMetadata validationMetadata;
    private final Field field;

    public ColumnMetadata(
            String columnName,
            boolean nullable,
            boolean unique,
            int length,
            boolean primaryKey,
            GenerationType generationType,
            ValidationMetadata validationMetadata,
            Field field) {
        this.columnName = columnName;
        this.primaryKey = primaryKey;
        this.nullable = nullable;
        this.unique = unique;
        this.length = length;
        this.generationType = generationType;
        this.validationMetadata = validationMetadata;
        this.field = field;
    }

    public String getColumnName() {
        return columnName;
    }

    public boolean isPrimaryKey() {
        return primaryKey;
    }

    public boolean isNullable() {
        return nullable;
    }

    public boolean isUnique() {
        return unique;
    }

    public int getLength() {
        return length;
    }

    public GenerationType getGenerationType() {
        return generationType;
    }

    public ValidationMetadata getValidationMetadata() {
        return validationMetadata;
    }

    public Field getField() {
        return field;
    }

    public Object getValue(Object entity) {
        try {
            return field.get(entity);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Failed to access field " + field.getName(), e);
        }
    }

    @Override
    public String toString() {
        return "ColumnMetadata{"
                + "columnName='"
                + columnName
                + '\''
                + ", primaryKey="
                + primaryKey
                + ", nullable="
                + nullable
                + ", unique="
                + unique
                + ", length="
                + length
                + ", generationType="
                + generationType
                + ", field="
                + field.getName()
                + '}';
    }
}
