package org.nazarius.VovkDataCore.api;

/** A transaction could not go on or be committed, for example because of another one. Its changes are not stored. */
public class TransactionException extends RuntimeException {
    public TransactionException(String message) {
        super(message);
    }

    public TransactionException(String message, Throwable cause) {
        super(message, cause);
    }
}
