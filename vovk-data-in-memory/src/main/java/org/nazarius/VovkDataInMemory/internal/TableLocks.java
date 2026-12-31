package org.nazarius.VovkDataInMemory.internal;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.nazarius.VovkDataInMemory.api.Table;

/** One lock for every table, taken by everyone who writes to it. A transaction holds it until it ends. */
public final class TableLocks {
    // Weak, so that a table that is no longer used can be freed
    private static final Map<Table, ReentrantLock> LOCKS = Collections.synchronizedMap(new WeakHashMap<>());

    private TableLocks() {}

    public static <T> T withLock(Table table, Supplier<T> action) {
        ReentrantLock lock = lockOf(table);
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    static ReentrantLock lockOf(Table table) {
        return LOCKS.computeIfAbsent(table, key -> new ReentrantLock());
    }
}
