package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;

public interface Storage {

    Table getTable(Class<?> clazz);

    Table getTable(String tableName);

    boolean hasTable(Class<?> clazz);

    Collection<Table> getTables();

    Table registerTable(Class<?> clazz);
}
