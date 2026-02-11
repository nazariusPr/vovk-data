package org.nazarius.VovkDataCore.utils;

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
}
