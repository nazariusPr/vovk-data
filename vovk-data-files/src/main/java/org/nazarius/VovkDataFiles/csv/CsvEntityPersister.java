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
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;
import org.nazarius.VovkDataFiles.api.FileLocks;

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
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        if (id == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        return rewriteWithDelete(descriptor, metadata, entity -> {
            Object pkValue = primaryKey.getValue(entity);
            return pkValue != null && pkValue.equals(id);
        });
    }

    @Override
    public <T> int deleteByIds(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<Object> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return rewriteWithDelete(descriptor, metadata, entity -> {
            Object pkValue = primaryKey.getValue(entity);
            return pkValue != null && ids.contains(pkValue);
        });
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return delete(descriptor, metadata, (Predicate<T>) entity -> true);
    }

    @Override
    public <T> int delete(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteWithDelete(descriptor, metadata, predicate);
    }

    @Override
    public <T> int update(CsvFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Object id = requirePrimaryKeyValue(metadata, entity);

        return rewriteWithReplace(
                descriptor,
                metadata,
                existing -> {
                    Object existingId = primaryKey.getValue(existing);
                    return existingId != null && existingId.equals(id);
                },
                entity);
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

    private <T> int insertLocked(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        // Only AUTO keys are numeric sequences; UUID and manual keys must not be read as numbers
        long currentId =
                primaryKey.getGenerationType() == GenerationType.AUTO ? getCurrentId(descriptor, metadata) : 0L;
        // Manual keys come from the caller, so they can repeat
        Set<Object> usedIds = primaryKey.getGenerationType() == GenerationType.MANUAL
                ? getExistingIds(descriptor, metadata)
                : Set.of();
        for (T entity : entities) {
            validator.validateOrThrow(entity, metadata);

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

        return rewriteWithAppend(descriptor, metadata, entities);
    }

    private <T> int rewriteWithAppend(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        return rewriteCsvAtomically(descriptor, metadata, Function.identity(), entities);
    }

    private <T> int rewriteWithReplace(
            CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> matcher, T replacement) {
        return rewriteCsvAtomically(descriptor, metadata, entity -> matcher.test(entity) ? replacement : entity, null);
    }

    private <T> int rewriteWithDelete(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteCsvAtomically(descriptor, metadata, entity -> predicate.test(entity) ? null : entity, null);
    }

    private <T> int rewriteCsvAtomically(
            CsvFileDescriptor descriptor,
            TableMetadata<T> metadata,
            Function<T, T> transformer,
            Collection<T> appendedEntities) {
        return FileLocks.withLock(
                descriptor.getPath(), () -> rewriteCsv(descriptor, metadata, transformer, appendedEntities));
    }

    private <T> int rewriteCsv(
            CsvFileDescriptor descriptor,
            TableMetadata<T> metadata,
            Function<T, T> transformer,
            Collection<T> appendedEntities) {
        Path path = descriptor.getPath();
        CsvContent content = reader.read(descriptor, metadata);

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

        for (CSVRecord record : content.records()) {
            T entity = reader.toEntity(record, metadata, content.positions());
            T transformed = transformer.apply(entity);

            if (transformed == null) {
                affected++; // deleted
                continue;
            }

            if (!transformed.equals(entity)) {
                affected++; // updated
            }

            lines.add(toLine(mapper.mapToRow(transformed, metadata), metadata, positions, width, record));
        }

        if (appendedEntities != null) {
            for (T entity : appendedEntities) {
                lines.add(toLine(mapper.mapToRow(entity, metadata), metadata, positions, width, null));
                affected++;
            }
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
            Path tempFile = Files.createTempFile(path.getParent(), "temp-", ".csv");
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
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return reader.findAll(descriptor, metadata).stream()
                .map(primaryKey::getValue)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private <T> long getCurrentId(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return reader.findAll(descriptor, metadata).stream()
                .filter(Objects::nonNull)
                .map(primaryKey::getValue)
                .filter(Objects::nonNull)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
