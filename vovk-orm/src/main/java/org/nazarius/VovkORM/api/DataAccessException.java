package org.nazarius.VovkORM.api;

/** A failure reported by the database; the cause is the driver's {@link java.sql.SQLException} */
public class DataAccessException extends RuntimeException {
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
