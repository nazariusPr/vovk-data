package org.nazarius.VovkDataCore.api;

/**
 * A transaction started with {@link EntityManager#beginTransaction()}. It is rolled back when it is closed without a
 * commit, so it fits into a try-with-resources statement:
 *
 * <pre>{@code
 * try (Transaction transaction = manager.beginTransaction()) {
 *     manager.save(order, Order.class);
 *     manager.update(customer, Customer.class);
 *     transaction.commit();
 * }
 * }</pre>
 */
public interface Transaction extends AutoCloseable {
    /**
     * Makes all changes permanent and ends the transaction. If that fails, or if a save, an update or a cascading delete
     * has failed before, everything is rolled back and an exception is thrown.
     */
    void commit();

    /**
     * Undoes all changes and ends the transaction. Saved entities lose the primary keys they were given; their other
     * fields stay as they are.
     */
    void rollback();

    /** Whether the transaction has been neither committed nor rolled back */
    boolean isActive();

    /** Rolls the transaction back if it is still active */
    @Override
    void close();
}
