package org.nazarius.VovkDataCore.metadata;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.engine.relation.LazyProxy;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.utils.GeneralUtils;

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

    /** Type of the values in this column */
    public Class<?> getType() {
        return field.getType();
    }

    /** The columns behind this one: itself, unless it is a composite key */
    public List<? extends ColumnMetadata> getParts() {
        return List.of(this);
    }

    public List<String> getColumnNames() {
        return getParts().stream().map(ColumnMetadata::getColumnName).toList();
    }

    /** The value in a row, converted to the type of this column */
    public Object read(Row row) {
        return GeneralUtils.convertValue(row.get(columnName), getType());
    }

    /** The values that a value of this column has in each of {@link #getParts()} */
    public List<Object> split(Object value) {
        return Collections.singletonList(value);
    }

    public Object getValue(Object entity) {
        // The key of a lazy entity is known without loading it
        if (primaryKey && entity instanceof LazyProxy proxy) {
            return proxy.vovkLazyLoader().getId();
        }
        try {
            return field.get(LazyEntities.unwrap(entity));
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
