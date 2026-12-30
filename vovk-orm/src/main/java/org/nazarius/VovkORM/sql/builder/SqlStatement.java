package org.nazarius.VovkORM.sql.builder;

import java.util.List;
import java.util.function.Function;

/** SQL text with '?' placeholders, together with the values to bind to them. */
public record SqlStatement(String sql, List<Object> parameters) {

    /** Renders each value as a placeholder and collects it. NULL stays in the SQL text, as in "IS NULL". */
    static Function<Object, String> placeholders(List<Object> parameters) {
        return value -> {
            if (value == null) {
                return "NULL";
            }
            parameters.add(value);
            return "?";
        };
    }
}
