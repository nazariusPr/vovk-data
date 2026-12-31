package org.nazarius.VovkORM.engine.transaction;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.nazarius.VovkDataCore.engine.transaction.TransactionScope;
import org.nazarius.VovkORM.api.DataAccessException;

/** The connection of one transaction. It is only taken when it is needed, so that tables can be created before that. */
public class JdbcTransaction implements TransactionScope {
    private final DataSource dataSource;
    private Connection connection;
    private boolean autoCommit;

    public JdbcTransaction(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean isStarted() {
        return connection != null;
    }

    public Connection getConnection() {
        if (connection == null) {
            try {
                Connection opened = dataSource.getConnection();
                try {
                    autoCommit = opened.getAutoCommit();
                    opened.setAutoCommit(false);
                } catch (SQLException | RuntimeException e) {
                    opened.close();
                    throw e;
                }
                connection = opened;
            } catch (SQLException e) {
                throw new DataAccessException("Failed to start a transaction", e);
            }
        }
        return connection;
    }

    @Override
    public void commit() {
        if (connection == null) {
            return;
        }

        try {
            connection.commit();
        } catch (SQLException e) {
            DataAccessException failure = new DataAccessException("Failed to commit the transaction", e);
            try {
                rollback();
            } catch (DataAccessException rollbackFailure) {
                failure.addSuppressed(rollbackFailure);
            }
            throw failure;
        }
        release(true);
    }

    @Override
    public void rollback() {
        if (connection == null) {
            return;
        }

        try {
            connection.rollback();
        } catch (SQLException e) {
            // Turning auto-commit back on would commit what could not be rolled back
            release(false);
            throw new DataAccessException("Failed to roll the transaction back", e);
        }
        release(true);
    }

    // The outcome is already decided here, so a failure must not make it look different
    private void release(boolean restoreAutoCommit) {
        try (Connection closing = connection) {
            if (restoreAutoCommit) {
                // Pooled connections are reused, so hand them back as they came
                closing.setAutoCommit(autoCommit);
            }
        } catch (SQLException ignored) {
            // The connection is broken, and a pool replaces such ones
        } finally {
            connection = null;
        }
    }
}
