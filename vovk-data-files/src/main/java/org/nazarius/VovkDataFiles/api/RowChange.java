package org.nazarius.VovkDataFiles.api;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * A change to the rows of a file. The result has the same size and order: a deleted row becomes null, a replaced one
 * another row, and the rest stay the same instances and are written back as they were read.
 */
@FunctionalInterface
public interface RowChange {
    List<Row> apply(List<Row> rows);

    static RowChange none() {
        return rows -> rows;
    }

    static RowChange replace(Object id, Row replacement) {
        return forEach(row -> id.equals(row.getId()) ? replacement : row);
    }

    /** @param replacements by ID */
    static RowChange replaceAll(Map<Object, Row> replacements) {
        return forEach(row -> row.getId() == null ? row : replacements.getOrDefault(row.getId(), row));
    }

    static RowChange delete(Predicate<Row> matcher) {
        return forEach(row -> matcher.test(row) ? null : row);
    }

    static <T> RowChange deleteEntities(EntityMapper mapper, TableMetadata<T> metadata, Predicate<T> matcher) {
        return rows -> {
            List<T> entities = mapper.mapToEntities(rows, metadata);
            List<Row> result = new ArrayList<>(rows);
            for (int i = 0; i < rows.size(); i++) {
                if (matcher.test(entities.get(i))) {
                    result.set(i, null);
                }
            }
            return result;
        };
    }

    private static RowChange forEach(UnaryOperator<Row> change) {
        return rows -> {
            List<Row> result = new ArrayList<>(rows);
            result.replaceAll(change);
            return result;
        };
    }
}
