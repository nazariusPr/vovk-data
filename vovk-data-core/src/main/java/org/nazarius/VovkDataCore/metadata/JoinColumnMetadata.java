package org.nazarius.VovkDataCore.metadata;

import java.lang.reflect.Field;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.utils.MetadataUtils;

/** A foreign key column: the field holds the related entity, the column holds its primary key */
public class JoinColumnMetadata extends ColumnMetadata {
    private final ColumnMetadata targetKey;
    private final KeyPartMetadata keyPart;

    public JoinColumnMetadata(
            String columnName,
            boolean nullable,
            boolean unique,
            ValidationMetadata validationMetadata,
            Field field,
            ColumnMetadata targetKey,
            KeyPartMetadata keyPart) {
        super(columnName, nullable, unique, 255, false, GenerationType.NONE, validationMetadata, field);
        this.targetKey = targetKey;
        this.keyPart = keyPart;
    }

    /** The part of the entity's own primary key that shares this column; usually null */
    public KeyPartMetadata getKeyPart() {
        return keyPart;
    }

    @Override
    public Class<?> getType() {
        return targetKey.getType();
    }

    /** Primary key of the related entity, or null if there is none */
    @Override
    public Object getValue(Object entity) {
        Object related = super.getValue(entity);

        if (related == null) {
            if (!isNullable()) {
                throw new IllegalStateException("Relationship " + describe() + " is not optional, but it is null");
            }
            return null;
        }
        return keyOf(related);
    }

    /** Primary key of an entity that this relationship can refer to */
    public Object keyOf(Object related) {
        if (!MetadataUtils.hasPrimaryKeyValue(targetKey, related)) {
            throw new IllegalStateException("Relationship " + describe()
                    + " refers to an entity that is not saved yet. Save it first or add CascadeType.PERSIST");
        }
        return targetKey.getValue(related);
    }

    private String describe() {
        return getField().getDeclaringClass().getSimpleName() + "." + getField().getName();
    }
}
