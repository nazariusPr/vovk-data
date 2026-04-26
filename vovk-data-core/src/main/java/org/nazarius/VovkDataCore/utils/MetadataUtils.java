package org.nazarius.VovkDataCore.utils;

import java.lang.reflect.Field;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public class MetadataUtils {
    private MetadataUtils() {}

    public static <T> ColumnMetadata requirePrimaryKey(TableMetadata<T> metadata) {
        ColumnMetadata pk = metadata.getPrimaryKey();
        if (pk == null) {
            throw new IllegalStateException(String.format(
                    "Entity %s has no primary key defined", metadata.getClazz().getSimpleName()));
        }
        return pk;
    }

    public static <T> Object requirePrimaryKeyValue(TableMetadata<T> metadata, T entity) {
        ColumnMetadata pk = requirePrimaryKey(metadata);

        Object value = pk.getValue(entity);
        if (value == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }
        return value;
    }

    public static <T> void setPrimaryKeyValue(TableMetadata<T> metadata, T entity, Object value) {
        ColumnMetadata pk = requirePrimaryKey(metadata);

        Field field = pk.getField();
        if (field == null) {
            throw new IllegalStateException(String.format(
                    "Primary key field is not accessible for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        try {
            field.set(entity, value);
        } catch (IllegalAccessException e) {
            throw new RuntimeException(
                    String.format(
                            "Failed to set primary key value for entity %s",
                            metadata.getClazz().getSimpleName()),
                    e);
        }
    }
}
