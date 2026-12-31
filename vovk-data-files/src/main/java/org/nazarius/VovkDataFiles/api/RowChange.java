package org.nazarius.VovkDataFiles.api;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.validator.UniqueColumns;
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

    /**
     * Replaces the rows with the same IDs. Fails if these rows, or those that are inserted along with this change, break
     * a unique column.
     */
    static RowChange replace(List<Row> replaced, List<Row> inserted, UniqueColumns uniqueColumns) {
        Map<Object, Row> replacements = new HashMap<>();
        replaced.forEach(row -> replacements.put(row.getId(), row));
        RowChange change = forEach(row -> row.getId() == null ? row : replacements.getOrDefault(row.getId(), row));

        return rows -> {
            uniqueColumns.requireFree(inserted, replaced, () -> rows);
            return change.apply(rows);
        };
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
