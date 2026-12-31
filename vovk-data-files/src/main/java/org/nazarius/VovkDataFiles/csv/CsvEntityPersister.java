package org.nazarius.VovkDataFiles.csv;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.validator.UniqueColumns;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;
import org.nazarius.VovkDataFiles.api.FileLocks;
import org.nazarius.VovkDataFiles.api.FileValues;
import org.nazarius.VovkDataFiles.api.RowChange;

public class CsvEntityPersister implements FileEntityPersister<CsvFileDescriptor> {
    private final EntityValidator validator;
    private final CsvEntityReader reader;
    private final EntityMapper mapper;

    public CsvEntityPersister(EntityValidator validator, CsvEntityReader reader, EntityMapper mapper) {
        this.validator = validator;
        this.reader = reader;
        this.mapper = mapper;
    }

    @Override
    public <T> int deleteById(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        requirePrimaryKey(metadata);

        if (id == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        return rewrite(descriptor, metadata, RowChange.delete(row -> id.equals(row.getId())));
    }

    @Override
    public <T> int deleteByIds(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<Object> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        requirePrimaryKey(metadata);
        // Copied, because some collections do not accept a lookup of null
        Set<Object> wanted = new HashSet<>(ids);

        return rewrite(
                descriptor, metadata, RowChange.delete(row -> row.getId() != null && wanted.contains(row.getId())));
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return rewrite(descriptor, metadata, RowChange.delete(row -> true));
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewrite(descriptor, metadata, RowChange.deleteEntities(mapper, metadata, predicate));
    }

    @Override
    public <T> int update(CsvFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        requirePrimaryKeyValue(metadata, entity);
        List<Row> replaced = List.of(mapper.mapToRow(entity, metadata));
        return rewrite(descriptor, metadata, RowChange.replace(replaced, List.of(), new UniqueColumns(metadata, true)));
    }

    @Override
    public <T> int insert(CsvFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        List<T> entities = List.of(entity);
        return insert(descriptor, metadata, entities);
    }

    @Override
    public <T> int insert(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }

        return FileLocks.withLock(descriptor.getPath(), () -> insertLocked(descriptor, metadata, entities));
    }

    @Override
    public void writeRows(
            CsvFileDescriptor descriptor, TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        FileValues.requireReadable(inserted, metadata);
        FileValues.requireReadable(replaced, metadata);

        rewrite(
                descriptor,
                metadata,
                RowChange.replace(replaced, inserted, new UniqueColumns(metadata, true)),
                inserted);
    }

    @Override
    public void create(CsvFileDescriptor descriptor, TableMetadata<?> metadata) {
        List<String> header = metadata.getColumns().values().stream()
                .map(ColumnMetadata::getColumnName)
                .toList();
        write(descriptor, descriptor.getPath(), header, List.of());
    }

    @Override
    public void addMissingColumns(CsvFileDescriptor descriptor, TableMetadata<?> metadata) {
        FileLocks.withLock(descriptor.getPath(), () -> {
            CsvContent content = reader.read(descriptor, metadata, true);
            // Also true without a header: a file that is empty gets one with the first entity
            boolean complete = metadata.getColumns().values().stream()
                    .allMatch(column -> content.positions().containsKey(column.getColumnName()));
            return complete ? 0 : rewriteCsv(descriptor, metadata, content, RowChange.none(), List.of());
        });
    }

    private <T> int insertLocked(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        // Before any entity gets a key, because a rejected one must not look saved
        entities.forEach(entity -> validator.validateOrThrow(entity, metadata));
        new UniqueColumns(metadata, true).requireFree(entities, () -> reader.fetchStore(descriptor, metadata)
                .rows());

        // Only AUTO keys are numeric sequences; UUID and manual keys must not be read as numbers
        long currentId =
                primaryKey.getGenerationType() == GenerationType.AUTO ? getCurrentId(descriptor, metadata) : 0L;
        // Manual keys come from the caller, so they can repeat
        Set<Object> usedIds = primaryKey.getGenerationType() == GenerationType.MANUAL
                ? getExistingIds(descriptor, metadata)
                : Set.of();
        for (T entity : entities) {
            Object id;
            switch (primaryKey.getGenerationType()) {
                case MANUAL -> {
                    id = MetadataUtils.requirePrimaryKeyValue(metadata, entity);
                    if (!usedIds.add(id)) {
                        throw new IllegalStateException("Duplicate id: " + id);
                    }
                }
                case AUTO -> {
                    currentId++;
                    id = convertValue(currentId, primaryKey.getField().getType());
                }
                case UUID -> id = convertValue(
                        UUID.randomUUID().toString(), primaryKey.getField().getType());
                default -> throw new IllegalStateException(
                        "Unsupported GenerationType: " + primaryKey.getGenerationType());
            }

            if (primaryKey.getGenerationType() != GenerationType.MANUAL) {
                MetadataUtils.setPrimaryKeyValue(metadata, entity, id);
            }
        }

        List<Row> rows = entities.stream()
                .map(entity -> mapper.mapToRow(entity, metadata))
                .toList();
        return rewrite(descriptor, metadata, RowChange.none(), rows);
    }

    private <T> int rewrite(CsvFileDescriptor descriptor, TableMetadata<T> metadata, RowChange change) {
        return rewrite(descriptor, metadata, change, List.of());
    }

    private <T> int rewrite(
            CsvFileDescriptor descriptor, TableMetadata<T> metadata, RowChange change, List<Row> appendedRows) {
        return FileLocks.withLock(
                descriptor.getPath(),
                () -> rewriteCsv(descriptor, metadata, reader.read(descriptor, metadata), change, appendedRows));
    }

    private <T> int rewriteCsv(
            CsvFileDescriptor descriptor,
            TableMetadata<T> metadata,
            CsvContent content,
            RowChange change,
            List<Row> appendedRows) {
        Path path = descriptor.getPath();

        // Keep the file's own column order and its unknown columns; new entity columns go to the end
        List<String> header = new ArrayList<>(content.header());
        Map<String, Integer> positions = new HashMap<>(content.positions());
        if (descriptor.hasHeader()) {
            for (ColumnMetadata column : metadata.getColumns().values()) {
                if (!positions.containsKey(column.getColumnName())) {
                    positions.put(column.getColumnName(), header.size());
                    header.add(column.getColumnName());
                }
            }
        }
        int width = descriptor.hasHeader() ? header.size() : positions.size();

        List<List<Object>> lines = new ArrayList<>();
        int affected = 0;

        List<Row> rows = new ArrayList<>();
        for (CSVRecord record : content.records()) {
            rows.add(reader.toRow(record, metadata, content.positions()));
        }
        List<Row> changedRows = change.apply(rows);

        for (int i = 0; i < rows.size(); i++) {
            Row row = changedRows.get(i);
            if (row != rows.get(i)) {
                affected++; // deleted or updated
            }
            if (row != null) {
                lines.add(toLine(
                        row, metadata, positions, width, content.records().get(i)));
            }
        }

        for (Row row : appendedRows) {
            lines.add(toLine(row, metadata, positions, width, null));
            affected++;
        }

        write(descriptor, path, header, lines);
        return affected;
    }

    private <T> List<Object> toLine(
            Row row, TableMetadata<T> metadata, Map<String, Integer> positions, int width, CSVRecord original) {
        List<Object> line = new ArrayList<>();
        if (original != null) {
            original.forEach(line::add);
        }
        while (line.size() < width) {
            line.add(null);
        }

        for (ColumnMetadata column : metadata.getColumns().values()) {
            line.set(positions.get(column.getColumnName()), row.get(column.getColumnName()));
        }
        return line;
    }

    private void write(CsvFileDescriptor descriptor, Path path, List<String> header, List<List<Object>> lines) {
        CSVFormat format = CSVFormat.DEFAULT
                .builder()
                .setDelimiter(descriptor.getDelimiter())
                .build();

        try {
            Path tempFile = Files.createTempFile(path.toAbsolutePath().getParent(), "temp-", ".csv");
            try {
                try (BufferedWriter writer = Files.newBufferedWriter(tempFile);
                        CSVPrinter printer = new CSVPrinter(writer, format)) {

                    if (descriptor.hasHeader()) {
                        printer.printRecord(header);
                    }

                    for (List<Object> line : lines) {
                        printer.printRecord(line);
                    }
                }

                Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                // Already gone after a successful move
                Files.deleteIfExists(tempFile);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to rewrite CSV file atomically: " + path, e);
        }
    }

    private <T> Set<Object> getExistingIds(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return reader.fetchStore(descriptor, metadata).rows().stream()
                .map(Row::getId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private <T> long getCurrentId(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return reader.fetchStore(descriptor, metadata).rows().stream()
                .map(Row::getId)
                .filter(Objects::nonNull)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
