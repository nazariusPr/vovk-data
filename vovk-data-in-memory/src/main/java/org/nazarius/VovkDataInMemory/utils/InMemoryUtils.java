package org.nazarius.VovkDataInMemory.utils;

import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;

public class InMemoryUtils {
    private InMemoryUtils() {}

    public static <T> Table requireTable(Storage storage, TableMetadata<T> metadata) {

        String tableName = metadata.getTableName();

        if (!storage.hasTable(tableName)) {
            throw new IllegalStateException("Table not registered: " + tableName);
        }

        return storage.getTable(tableName);
    }
}
