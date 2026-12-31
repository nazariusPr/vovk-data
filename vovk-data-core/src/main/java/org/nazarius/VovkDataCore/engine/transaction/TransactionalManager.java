package org.nazarius.VovkDataCore.engine.transaction;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import org.nazarius.VovkDataCore.api.CopyResult;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.api.Transaction;
import org.nazarius.VovkDataCore.api.TransactionException;
import org.nazarius.VovkDataCore.engine.cache.L1CacheManager;
import org.nazarius.VovkDataCore.engine.relation.CascadeExecutor;
import org.nazarius.VovkDataCore.engine.relation.RelationOperations;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.transfer.RowImporter;
import org.nazarius.VovkDataCore.enums.ConflictMode;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * The part of transactions that is the same for all data sources: binding them to a thread, and keeping entities and
 * the cache consistent with their outcome.
 *
 * <p>The cache is shared by all threads and only knows committed data. A transaction therefore does not use it, and
 * clears what it has changed after the commit.
 */
public abstract class TransactionalManager<S extends TransactionScope> extends L1CacheManager implements EntityManager {
    private final ThreadLocal<ManagedTransaction> current = new ThreadLocal<>();

    /** Starts a transaction in the data source */
    protected abstract S openScope();

    /** Gives access to single operations, which take part in the current transaction */
    protected abstract <R> R withOperations(Function<RelationOperations, R> action);

    /** The transaction of the current thread, or null */
    protected final S currentScope() {
        ManagedTransaction transaction = current.get();
        return transaction == null ? null : transaction.scope;
    }

    @Override
    public Transaction beginTransaction() {
        if (current.get() != null) {
            throw new IllegalStateException("This thread already has an active transaction. Commit it or roll it back"
                    + " first, or use inTransaction to take part in it");
        }
        ManagedTransaction transaction = new ManagedTransaction(openScope());
        current.set(transaction);
        return transaction;
    }

    @Override
    public <R> R inTransaction(Supplier<R> action) {
        ManagedTransaction outer = current.get();
        if (outer != null) {
            try {
                return action.get();
            } catch (RuntimeException | Error e) {
                outer.fail(e);
                throw e;
            }
        }

        try (Transaction transaction = beginTransaction()) {
            R result = action.get();
            transaction.commit();
            return result;
        }
    }

    @Override
    public void inTransaction(Runnable action) {
        inTransaction(() -> {
            action.run();
            return null;
        });
    }

    @Override
    public <T> CopyResult importRows(Iterable<Row> rows, Class<T> clazz, ConflictMode mode) {
        TableMetadata<T> metadata = DefaultEntityScanner.scanStatic(clazz);
        prepare(clazz);
        return inTransaction(() -> {
            cacheClear(clazz);
            return withOperations(operations -> new RowImporter(operations, metadata).run(rows, mode));
        });
    }

    /** Runs one operation that may be passed on to related entities */
    protected int cascade(RelationOperations operations, ToIntFunction<CascadeExecutor> action) {
        ManagedTransaction transaction = current.get();
        CascadeExecutor cascade = new CascadeExecutor(operations);
        try {
            int result = action.applyAsInt(cascade);
            if (transaction != null) {
                transaction.rollbackActions.push(cascade::restoreKeys);
            }
            return result;
        } catch (RuntimeException | Error e) {
            if (transaction != null) {
                cascade.restoreKeys();
                // Some of the related entities may have been written already
                transaction.fail(e);
            }
            throw e;
        } finally {
            cascade.getRelatedClasses().forEach(this::cacheClear);
        }
    }

    @Override
    protected <T> T cacheGet(Object id, Class<T> clazz) {
        return current.get() != null ? null : super.cacheGet(id, clazz);
    }

    @Override
    protected <T> void cachePut(Object id, T entity, Class<T> clazz) {
        if (!postponedToCommit(clazz)) {
            super.cachePut(id, entity, clazz);
        }
    }

    @Override
    protected <T> void cacheEvict(Object id, Class<T> clazz) {
        if (!postponedToCommit(clazz)) {
            super.cacheEvict(id, clazz);
        }
    }

    @Override
    protected void cacheClear(Class<?> clazz) {
        if (!postponedToCommit(clazz)) {
            super.cacheClear(clazz);
        }
    }

    @Override
    protected void cacheClearAll() {
        ManagedTransaction transaction = current.get();
        if (transaction != null) {
            transaction.everythingChanged = true;
        } else {
            super.cacheClearAll();
        }
    }

    /** Within a transaction, a change to the cache only means that the class has to be cleared after the commit */
    private boolean postponedToCommit(Class<?> clazz) {
        ManagedTransaction transaction = current.get();
        if (transaction == null) {
            return false;
        }
        transaction.changedClasses.add(clazz);
        return true;
    }

    private final class ManagedTransaction implements Transaction {
        private final S scope;
        private final Thread owner = Thread.currentThread();
        private final Set<Class<?>> changedClasses = new HashSet<>();
        private final Deque<Runnable> rollbackActions = new ArrayDeque<>();
        private boolean everythingChanged;
        private Throwable failure;
        private volatile boolean active = true;

        private ManagedTransaction(S scope) {
            this.scope = scope;
        }

        @Override
        public void commit() {
            requireActive();
            if (failure != null) {
                rollback();
                throw new TransactionException(
                        "The transaction was rolled back, because an operation in it has failed", failure);
            }

            end();
            try {
                scope.commit();
            } catch (RuntimeException | Error e) {
                undoInEntities();
                throw e;
            } finally {
                // Not earlier: until the commit other threads still read, and would cache, the old state
                if (everythingChanged) {
                    cacheClearAll();
                } else {
                    changedClasses.forEach(TransactionalManager.this::cacheClear);
                }
            }
        }

        @Override
        public void rollback() {
            requireActive();
            end();
            try {
                scope.rollback();
            } finally {
                undoInEntities();
            }
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public void close() {
            if (active) {
                rollback();
            }
        }

        private void fail(Throwable reason) {
            if (failure == null) {
                failure = reason;
            }
        }

        private void undoInEntities() {
            while (!rollbackActions.isEmpty()) {
                rollbackActions.pop().run();
            }
        }

        private void end() {
            active = false;
            current.remove();
        }

        private void requireActive() {
            if (!active) {
                throw new IllegalStateException("The transaction has already been committed or rolled back");
            }
            if (Thread.currentThread() != owner) {
                throw new IllegalStateException("A transaction can only be ended by the thread that started it");
            }
        }
    }
}
