package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;

public interface Storage {
    Table getTable(String tableName);

    boolean hasTable(String tableName);

    Collection<Table> getTables();

    Table registerTable(String tableName);

    void unregisterTable(String tableName);
}
