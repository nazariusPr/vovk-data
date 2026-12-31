package org.nazarius.VovkDataCore.engine.validator;

import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.transfer.RowImporter;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * Keeps the values of unique columns unique in storages that do not do so themselves. As in SQL, null can repeat.
 *
 * <p>Only values that are new are checked, so that stored entities which already share a value can still be changed.
 */
public final class UniqueColumns {
    private final TableMetadata<?> metadata;
    private final List<ColumnMetadata> columns;
    private final boolean emptyIsNull;

    /** @param emptyIsNull whether the storage cannot tell an empty text from null */
    public UniqueColumns(TableMetadata<?> metadata, boolean emptyIsNull) {
        this.metadata = metadata;
        this.emptyIsNull = emptyIsNull;
        this.columns = metadata.getColumns().values().stream()
                .filter(column -> column.isUnique() && !column.isPrimaryKey())
                .toList();
    }

    /** Checks entities that are about to be inserted, and may not have a primary key yet */
    public void requireFree(Collection<?> entities, Supplier<? extends Collection<Row>> stored) {
        if (columns.isEmpty()) {
            return;
        }

        List<Row> rows = new ArrayList<>();
        for (Object entity : entities) {
            LinkedHashMap<String, Object> values = new LinkedHashMap<>();
            columns.forEach(column -> values.put(column.getColumnName(), column.getValue(entity)));
            rows.add(new DataRow(null, values));
        }
        requireFree(rows, List.of(), stored);
    }

    /** @param replaced new values of stored rows with the same primary key; ignored if there is no such row */
    public void requireFree(
            Collection<Row> inserted, Collection<Row> replaced, Supplier<? extends Collection<Row>> stored) {
        if (columns.isEmpty()) {
            return;
        }

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Map<Object, Row> replacements = new HashMap<>();
        replaced.forEach(row -> replacements.put(primaryKey.read(row), row));
        Collection<Row> storedRows = stored.get();

        for (ColumnMetadata column : columns) {
            Map<Object, Row> owners = new HashMap<>();
            List<Row> changed = new ArrayList<>();
            for (Row row : storedRows) {
                Row replacement = replacements.get(primaryKey.read(row));
                if (replacement == null || Objects.equals(valueOf(row, column), valueOf(replacement, column))) {
                    owners.put(valueOf(row, column), row);
                } else {
                    changed.add(replacement);
                }
            }

            changed.addAll(inserted);
            for (Row row : changed) {
                Object value = valueOf(row, column);
                Row owner = value == null ? null : owners.putIfAbsent(value, row);
                if (owner != null) {
                    throw new IllegalStateException("Cannot store " + describe(row) + ": column "
                            + column.getColumnName() + " is unique, but its value " + column.read(row)
                            + " already belongs to " + describe(owner));
                }
            }
        }
    }

    /** The value in a form that is equal whenever a database would find it equal */
    private Object valueOf(Row row, ColumnMetadata column) {
        return switch (column.read(row)) {
            case null -> null;
            case String text -> emptyIsNull && text.isEmpty() ? null : text;
            case BigDecimal number -> number.stripTrailingZeros();
            case byte[] bytes -> ByteBuffer.wrap(bytes);
            case Object value -> value;
        };
    }

    private String describe(Row row) {
        return requirePrimaryKey(metadata).read(row) == null
                ? "a new " + metadata.getClazz().getSimpleName()
                : RowImporter.describe(row, metadata);
    }
}
