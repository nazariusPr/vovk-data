package org.nazarius.VovkDataCore.engine.transaction;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import org.nazarius.VovkDataCore.api.TransactionException;

/** Locks that are held until the end of a transaction */
public final class TransactionLocks {
    // Two transactions can wait for each other, so none of them may wait forever
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private TransactionLocks() {}

    public static void lock(ReentrantLock lock, Object resource) {
        lock(lock, resource, TIMEOUT);
    }

    static void lock(ReentrantLock lock, Object resource, Duration timeout) {
        try {
            if (!lock.tryLock(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new TransactionException("Another transaction has been using " + resource + " for more than "
                        + timeout.toMillis() + " ms. Roll this one back and try again");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new TransactionException("Interrupted while waiting for " + resource, e);
        }
    }
}
