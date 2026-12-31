package org.nazarius.VovkDataCore.engine.transaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.Test;
import org.nazarius.VovkDataCore.api.TransactionException;

class TransactionLocksTest {

    @Test
    void doesNotWaitForever() throws Exception {
        ReentrantLock lock = new ReentrantLock();
        lock.lock();
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            Future<?> waiting =
                    executor.submit(() -> TransactionLocks.lock(lock, "file users.csv", Duration.ofMillis(50)));

            Throwable failure =
                    assertThrows(ExecutionException.class, waiting::get).getCause();
            assertInstanceOf(TransactionException.class, failure);
            assertTrue(failure.getMessage().contains("file users.csv"), failure.getMessage());
        }
        assertEquals(1, lock.getHoldCount());
    }

    @Test
    void canBeInterrupted() {
        ReentrantLock lock = new ReentrantLock();
        Thread.currentThread().interrupt();

        assertThrows(TransactionException.class, () -> TransactionLocks.lock(lock, "table users"));
        assertTrue(Thread.interrupted(), "the caller should still see the interruption");
        assertFalse(lock.isLocked());
    }
}
