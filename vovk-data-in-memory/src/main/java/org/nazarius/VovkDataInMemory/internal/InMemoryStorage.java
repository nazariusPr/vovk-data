package org.nazarius.VovkDataInMemory.internal;

import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;

public class InMemoryStorage implements Storage {

    private final Map<String, Table> tables = new ConcurrentHashMap<>();

    @Override
    public Table getTable(String tableName) {
        return tables.get(tableName);
    }

    @Override
    public boolean hasTable(String tableName) {
        return tables.containsKey(tableName);
    }

    @Override
    public Collection<Table> getTables() {
        return tables.values();
    }

    @Override
    public Table registerTable(String tableName) {
        return tables.computeIfAbsent(tableName, name -> new InMemoryTable());
    }

    @Override
    public void unregisterTable(String tableName) {
        tables.remove(tableName);
    }
}
