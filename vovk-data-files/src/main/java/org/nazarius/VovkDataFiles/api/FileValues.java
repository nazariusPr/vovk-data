package org.nazarius.VovkDataFiles.api;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;

import java.util.List;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.transfer.RowImporter;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** Files keep every value as text, which not every type can be read back from */
public final class FileValues {
    private FileValues() {}

    /** Rejects values that would be lost, such as a byte array, before anything is written */
    public static void requireReadable(List<Row> rows, TableMetadata<?> metadata) {
        for (Row row : rows) {
            for (ColumnMetadata column : metadata.getColumns().values()) {
                Object value = row.get(column.getColumnName());
                if (value != null && !(value instanceof String) && !isReadable(value, column.getType())) {
                    throw new IllegalStateException("Column " + column.getColumnName() + " of "
                            + RowImporter.describe(row, metadata) + " cannot be stored in a file: a "
                            + column.getType().getSimpleName() + " cannot be read back from its text");
                }
            }
        }
    }

    private static boolean isReadable(Object value, Class<?> type) {
        try {
            return value.equals(convertValue(value.toString(), type));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
