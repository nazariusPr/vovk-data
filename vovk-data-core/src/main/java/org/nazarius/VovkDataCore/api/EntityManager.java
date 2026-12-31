package org.nazarius.VovkDataCore.api;

import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

public interface EntityManager {
    <T> int save(T entity, Class<T> clazz);

    <T> int saveAll(Collection<T> entities, Class<T> clazz);

    <T> int update(T entity, Class<T> clazz);

    <T> Page<T> readPage(Pageable pageable, Class<T> clazz);

    <T> List<T> findAll(Class<T> clazz);

    <T> T findById(Object id, Class<T> clazz);

    <T> AbstractQuery<T> query(Class<T> clazz);

    // TO DO : make it independent of clazz ?
    <T> DataStore fetchStore(Class<T> clazz);

    <T> int deleteById(Object id, Class<T> clazz);

    <T> int deleteByIds(Collection<Object> ids, Class<T> clazz);

    <T> int delete(T entity, Class<T> clazz);

    <T> int deleteAll(Class<T> clazz);

    /**
     * Starts a transaction: from now on everything this thread does with this manager takes part in it, until it is
     * committed or rolled back. Other threads and other managers are not affected, and do not see the changes before
     * the commit.
     *
     * <p>Creating, registering and unregistering tables and files is not part of a transaction.
     *
     * @throws IllegalStateException if this thread already has an active transaction with this manager
     */
    Transaction beginTransaction();

    /**
     * Runs an action in a transaction, which is committed at the end, or rolled back if the action throws an exception.
     * If there is an active transaction already, the action takes part in it; should it fail then, the whole transaction
     * can only be rolled back.
     */
    <R> R inTransaction(Supplier<R> action);

    /** Like {@link #inTransaction(Supplier)}, for an action without a result */
    void inTransaction(Runnable action);
}
