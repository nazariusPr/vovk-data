package org.nazarius.VovkDataCore.engine.transaction;

/** What one transaction holds in a data source. Exactly one of the methods is called, once, and releases all of it. */
public interface TransactionScope {
    /** Stores all changes, or none of them if it throws an exception */
    void commit();

    void rollback();
}
