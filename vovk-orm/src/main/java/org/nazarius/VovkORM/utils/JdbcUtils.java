package org.nazarius.VovkORM.utils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.function.Function;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.sql.builder.SQLBuilder;
import org.nazarius.VovkORM.sql.builder.SqlStatement;
import org.nazarius.VovkORM.sql.dialect.Dialect;

public class JdbcUtils {
    private JdbcUtils() {}

    public static <T> T withStatement(Connection connection, String sql, Function<PreparedStatement, T> action) {
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            return action.apply(stmt);
        } catch (SQLException e) {
            // Anything unchecked comes from the action itself and already says what went wrong
            throw new DataAccessException("Failed to execute statement: " + sql, e);
        }
    }

    public static <T> T withStatement(
            Connection connection, SQLBuilder sqlBuilder, Dialect dialect, Function<PreparedStatement, T> action) {
        SqlStatement statement = sqlBuilder.toStatement(dialect);
        return withStatement(connection, statement.sql(), stmt -> {
            try {
                bind(stmt, statement.parameters(), dialect);
            } catch (SQLException e) {
                throw new DataAccessException("Failed to bind statement parameters", e);
            }
            return action.apply(stmt);
        });
    }

    public static void bind(PreparedStatement statement, List<Object> parameters, Dialect dialect) throws SQLException {
        for (int i = 0; i < parameters.size(); i++) {
            dialect.bind(statement, i + 1, parameters.get(i));
        }
    }
}
