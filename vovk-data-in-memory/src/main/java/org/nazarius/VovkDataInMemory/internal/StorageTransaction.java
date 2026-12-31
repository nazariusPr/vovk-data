package org.nazarius.VovkDataInMemory.internal;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.engine.transaction.TransactionLocks;
import org.nazarius.VovkDataCore.engine.transaction.TransactionScope;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;

/**
 * A storage as one transaction sees it: with a copy of every table it uses. The changes are applied to the real tables
 * on commit. A table is locked from its first use to the end, so other writers wait, while readers see the old rows.
 *
 * <p>Tables themselves are registered and unregistered at once, and a rollback does not undo that.
 */
public final class StorageTransaction implements Storage, TransactionScope {
    private final Storage storage;
    private final Map<Table, WorkingCopy> copies = new IdentityHashMap<>();

    /** @param original the rows that the copy started with */
    private record WorkingCopy(String name, Table table, Map<Object, Row> original) {}

    public StorageTransaction(Storage storage) {
        this.storage = storage;
    }

    @Override
    public Table getTable(String tableName) {
        Table table = storage.getTable(tableName);
        if (table == null) {
            return null;
        }

        WorkingCopy copy = copies.get(table);
        if (copy == null) {
            TransactionLocks.lock(TableLocks.lockOf(table), "table " + tableName);
            Map<Object, Row> rows = readRows(table);
            copy = new WorkingCopy(tableName, new InMemoryTable(rows), rows);
            copies.put(table, copy);
        }
        return copy.table();
    }

    @Override
    public boolean hasTable(String tableName) {
        return storage.hasTable(tableName);
    }

    @Override
    public Collection<Table> getTables() {
        return storage.getTables();
    }

    @Override
    public Table registerTable(String tableName) {
        storage.registerTable(tableName);
        return getTable(tableName);
    }

    @Override
    public void unregisterTable(String tableName) {
        storage.unregisterTable(tableName);
    }

    @Override
    public void commit() {
        try {
            Map<Table, Map<Object, Row>> changes = new IdentityHashMap<>();
            copies.forEach((table, copy) -> changes.put(table, findChanges(table, copy)));
            changes.forEach((table, rows) -> {
                if (!rows.isEmpty()) {
                    table.applyChanges(rows);
                }
            });
        } finally {
            release();
        }
    }

    @Override
    public void rollback() {
        release();
    }

    /** The new row for every changed ID, null for a deleted one */
    private static Map<Object, Row> findChanges(Table table, WorkingCopy copy) {
        Map<Object, Row> rows = readRows(copy.table());
        Set<Object> ids = new HashSet<>(rows.keySet());
        ids.addAll(copy.original().keySet());

        Map<Object, Row> changes = new HashMap<>();
        for (Object id : ids) {
            // Stored rows are replaced, never modified, so it is enough to compare references
            Row original = copy.original().get(id);
            if (rows.get(id) == original) {
                continue;
            }
            // The lock does not stop another manager in the same thread, or someone who uses the table directly
            if (table.findById(id).orElse(null) != original) {
                throw new TransactionException("Row " + id + " of table " + copy.name()
                        + " was changed by someone else during the transaction");
            }
            changes.put(id, rows.get(id));
        }
        return changes;
    }

    private void release() {
        copies.keySet().forEach(table -> TableLocks.lockOf(table).unlock());
        copies.clear();
    }

    private static Map<Object, Row> readRows(Table table) {
        Map<Object, Row> rows = new HashMap<>();
        for (Object id : table.findAllIds()) {
            table.findById(id).ifPresent(row -> rows.put(id, row));
        }
        return rows;
    }
}
