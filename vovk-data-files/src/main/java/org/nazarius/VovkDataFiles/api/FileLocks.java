package org.nazarius.VovkDataFiles.api;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.nazarius.VovkDataCore.engine.transaction.TransactionLocks;

/**
 * Serializes read-modify-write cycles on the same file within one JVM. It does not protect against other processes.
 */
public final class FileLocks {
    private static final Map<Path, ReentrantLock> LOCKS = new ConcurrentHashMap<>();

    private FileLocks() {}

    public static <T> T withLock(Path path, Supplier<T> action) {
        // In-memory descriptors have no path and are never written
        if (path == null) {
            return action.get();
        }

        ReentrantLock lock = lockOf(path);
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    /** Takes the lock for a whole transaction, which has to release it with {@link #unlock} */
    static void lock(Path path) {
        TransactionLocks.lock(lockOf(path), "file " + path);
    }

    static void unlock(Path path) {
        lockOf(path).unlock();
    }

    /** Drops the lock of a temporary file, which will not be used again */
    static void forget(Path path) {
        LOCKS.remove(keyOf(path));
    }

    private static ReentrantLock lockOf(Path path) {
        return LOCKS.computeIfAbsent(keyOf(path), key -> new ReentrantLock());
    }

    private static Path keyOf(Path path) {
        return path.toAbsolutePath().normalize();
    }
}
