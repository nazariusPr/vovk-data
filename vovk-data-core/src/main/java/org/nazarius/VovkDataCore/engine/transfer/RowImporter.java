package org.nazarius.VovkDataCore.engine.transfer;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.defaultIfPrimitive;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.nazarius.VovkDataCore.api.CopyResult;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.relation.RelationOperations;
import org.nazarius.VovkDataCore.enums.ConflictMode;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** Writes rows that come from another data source, together with their primary keys */
public final class RowImporter {
    private static final int MAX_KEYS_IN_MESSAGE = 5;

    private final RelationOperations operations;
    private final TableMetadata<?> metadata;
    private final ColumnMetadata primaryKey;

    public RowImporter(RelationOperations operations, TableMetadata<?> metadata) {
        this.operations = operations;
        this.metadata = metadata;
        this.primaryKey = requirePrimaryKey(metadata);
    }

    public CopyResult run(Iterable<Row> source, ConflictMode mode) {
        Map<Object, Row> rows = byKey(convert(source, metadata));
        if (rows.isEmpty()) {
            return new CopyResult(0, 0, 0);
        }

        Set<Object> existing = new HashSet<>();
        for (Row row : operations.find(metadata, primaryKey.getColumnNames(), primaryKey, rows.keySet())) {
            existing.add(primaryKey.read(row));
        }
        if (mode == ConflictMode.FAIL && !existing.isEmpty()) {
            throw new IllegalStateException(existing.size() + " of " + rows.size() + " "
                    + metadata.getClazz().getSimpleName() + " entities already exist in the target, with the keys "
                    + shorten(existing) + ". Use ConflictMode.SKIP or ConflictMode.REPLACE to copy anyway");
        }

        List<Row> inserted = new ArrayList<>();
        List<Row> replaced = new ArrayList<>();
        rows.forEach((key, row) -> {
            if (!existing.contains(key)) {
                inserted.add(row);
            } else if (mode == ConflictMode.REPLACE) {
                replaced.add(row);
            }
        });

        if (!inserted.isEmpty() || !replaced.isEmpty()) {
            operations.writeRows(metadata, referencedFirst(inserted), replaced);
        }
        return new CopyResult(inserted.size(), replaced.size(), rows.size() - inserted.size() - replaced.size());
    }

    /** Rows with exactly the columns of an entity, whose values have the types of its fields */
    public static List<Row> convert(Iterable<Row> rows, TableMetadata<?> metadata) {
        List<Row> converted = new ArrayList<>();
        for (Row row : rows) {
            LinkedHashMap<String, Object> values = new LinkedHashMap<>();
            for (ColumnMetadata column : metadata.getColumns().values()) {
                values.put(column.getColumnName(), convert(row, column, metadata));
            }
            converted.add(DataRow.of(metadata, values));
        }
        return converted;
    }

    private static Object convert(Row row, ColumnMetadata column, TableMetadata<?> metadata) {
        // A missing foreign key must not become a reference to the entity 0
        if (column instanceof JoinColumnMetadata) {
            Object key = column.read(row);
            if (key == null && !column.isNullable()) {
                throw new IllegalStateException("Relationship "
                        + column.getField().getName() + " is not optional, but it is null in "
                        + describe(row, metadata));
            }
            return key;
        }

        Class<?> type = column.getType();
        RuntimeException cause = null;
        try {
            Object value = column.isPrimaryKey() ? column.read(row) : defaultIfPrimitive(column.read(row), type);
            if (value == null || boxed(type).isInstance(value)) {
                return value;
            }
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            cause = e;
        }
        throw new IllegalStateException(
                "Column " + column.getColumnName() + " of " + describe(row, metadata) + " cannot be converted from "
                        + row.get(column.getColumnName()).getClass().getSimpleName() + " to " + type.getSimpleName(),
                cause);
    }

    /** Names a row in a message, for example "User 5" */
    public static String describe(Row row, TableMetadata<?> metadata) {
        List<Object> key = new ArrayList<>();
        requirePrimaryKey(metadata).getColumnNames().forEach(column -> key.add(row.get(column)));
        return metadata.getClazz().getSimpleName() + " " + (key.size() == 1 ? key.getFirst() : key);
    }

    private static Class<?> boxed(Class<?> type) {
        return type.isPrimitive() ? defaultIfPrimitive(null, type).getClass() : type;
    }

    private Map<Object, Row> byKey(List<Row> rows) {
        Map<Object, Row> byKey = new LinkedHashMap<>();
        for (Row row : rows) {
            Object key = primaryKey.read(row);
            if (key == null) {
                throw new IllegalStateException("Cannot copy "
                        + metadata.getClazz().getSimpleName() + " without a primary key: " + row.values());
            }
            if (byKey.put(key, row) != null) {
                throw new IllegalStateException(
                        "The source has several entities with the same primary key: " + describe(row, metadata));
            }
        }
        return byKey;
    }

    // Entities of one class can refer to each other, and a database may check that as soon as a row is inserted.
    // Rows that are in a suitable order already stay in it.
    private List<Row> referencedFirst(List<Row> rows) {
        List<JoinColumnMetadata> references = metadata.getRelations().stream()
                .filter(relation -> relation.isOwner() && relation.getTarget().getClazz() == metadata.getClazz())
                .map(RelationMetadata::getJoinColumn)
                .toList();
        if (references.isEmpty()) {
            return rows;
        }

        // Without recursion, because chains can be long
        Map<Object, Row> remaining = byKey(rows);
        List<Row> ordered = new ArrayList<>();
        for (Row first : rows) {
            Deque<Row> path = new ArrayDeque<>();
            if (remaining.remove(primaryKey.read(first)) != null) {
                path.push(first);
            }
            while (!path.isEmpty()) {
                Row referenced = null;
                for (JoinColumnMetadata reference : references) {
                    Object key = reference.read(path.peek());
                    if (referenced == null && key != null) {
                        referenced = remaining.remove(key);
                    }
                }
                if (referenced == null) {
                    ordered.add(path.pop());
                } else {
                    path.push(referenced);
                }
            }
        }
        return ordered;
    }

    private static String shorten(Collection<Object> keys) {
        List<String> first =
                keys.stream().limit(MAX_KEYS_IN_MESSAGE).map(String::valueOf).toList();
        return String.join(", ", first) + (keys.size() > MAX_KEYS_IN_MESSAGE ? ", ..." : "");
    }
}
