package org.nazarius.VovkDataCore.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.transfer.RowImporter;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.engine.validator.ValidationResult;
import org.nazarius.VovkDataCore.enums.ConflictMode;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * Copies entities from one data source to another, whatever kind they are:
 *
 * <pre>{@code
 * DataTransfer.from(csvManager).to(jdbcManager).copy(User.class, Order.class);
 * }</pre>
 *
 * <p>Entities keep their primary keys, also generated ones, so that relationships between them stay intact. Only the
 * given classes are copied; related entities of other classes are not.
 *
 * <p>Everything is written in one transaction of the target, or in its active one: if anything fails, nothing is
 * copied. All entities of a class are held in memory while it is copied.
 */
public final class DataTransfer {
    private final EntityManager source;
    private final EntityManager target;
    private final ConflictMode conflictMode;
    private final boolean validating;

    private DataTransfer(EntityManager source, EntityManager target, ConflictMode conflictMode, boolean validating) {
        this.source = source;
        this.target = target;
        this.conflictMode = conflictMode;
        this.validating = validating;
    }

    public static Source from(EntityManager source) {
        return new Source(Objects.requireNonNull(source, "source"));
    }

    /** The first half of a transfer, which still needs a target */
    public static final class Source {
        private final EntityManager source;

        private Source(EntityManager source) {
            this.source = source;
        }

        public DataTransfer to(EntityManager target) {
            Objects.requireNonNull(target, "target");
            if (source == target) {
                throw new IllegalArgumentException("Source and target must be different managers");
            }
            return new DataTransfer(source, target, ConflictMode.FAIL, true);
        }
    }

    /** By default {@link ConflictMode#FAIL} */
    public DataTransfer onConflict(ConflictMode mode) {
        return new DataTransfer(source, target, Objects.requireNonNull(mode, "mode"), validating);
    }

    /**
     * Copies entities even if they break the rules of {@link org.nazarius.VovkDataCore.annotations.Validate}, for
     * example a date that had to be in the future when it was saved.
     */
    public DataTransfer withoutValidation() {
        return new DataTransfer(source, target, conflictMode, false);
    }

    /** @param classes in any order: entities that others refer to are copied first */
    public CopyResult copy(Class<?>... classes) {
        if (classes.length == 0) {
            throw new IllegalArgumentException("At least one entity class is required");
        }
        List<TableMetadata<?>> ordered = referencedFirst(new LinkedHashSet<>(Arrays.asList(classes)));

        // All of them before the transaction, which may not be able to create tables once it has started
        target.prepare(classes);
        return target.inTransaction(() -> {
            CopyResult total = new CopyResult(0, 0, 0);
            for (TableMetadata<?> metadata : ordered) {
                total = total.plus(copy(metadata));
            }
            return total;
        });
    }

    private CopyResult copy(TableMetadata<?> metadata) {
        List<Row> rows = RowImporter.convert(source.fetchStore(metadata.getClazz()), metadata);
        if (validating) {
            rows.forEach(row -> validate(row, metadata));
        }
        return target.importRows(rows, metadata.getClazz(), conflictMode);
    }

    private static void validate(Row row, TableMetadata<?> metadata) {
        ValidationResult result = new DefaultEntityValidator().validateRow(row, metadata);
        if (!result.isValid()) {
            throw new IllegalArgumentException(
                    "Validation failed for " + RowImporter.describe(row, metadata) + ": " + result.getMessage());
        }
    }

    private static List<TableMetadata<?>> referencedFirst(Set<Class<?>> classes) {
        List<TableMetadata<?>> ordered = new ArrayList<>();
        Set<Class<?>> visited = new HashSet<>();
        classes.forEach(clazz -> addAfterReferenced(clazz, classes, visited, ordered));
        return ordered;
    }

    private static void addAfterReferenced(
            Class<?> clazz, Set<Class<?>> classes, Set<Class<?>> visited, List<TableMetadata<?>> ordered) {
        if (!classes.contains(clazz) || !visited.add(clazz)) {
            return;
        }
        TableMetadata<?> metadata = DefaultEntityScanner.scanStatic(clazz);
        for (RelationMetadata relation : metadata.getRelations()) {
            if (relation.isOwner()) {
                addAfterReferenced(relation.getTarget().getClazz(), classes, visited, ordered);
            }
        }
        ordered.add(metadata);
    }
}
