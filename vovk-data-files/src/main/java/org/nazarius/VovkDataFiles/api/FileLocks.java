package org.nazarius.VovkDataFiles.api;

import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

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

        ReentrantLock lock = LOCKS.computeIfAbsent(path.toAbsolutePath().normalize(), key -> new ReentrantLock());
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }
}
