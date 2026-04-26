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
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;

// TO DO :
// 1. enhance with pk uniqueness
// 2. take into considerations headers before persist action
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

        long currentId = (Long) getCurrentId(descriptor, metadata);
        for (T entity : entities) {
            validator.validateOrThrow(entity, metadata);

            Object id;
            ColumnMetadata primaryKey = requirePrimaryKey(metadata);
            switch (primaryKey.getGenerationType()) {
                case MANUAL -> id = MetadataUtils.requirePrimaryKeyValue(metadata, entity);
                case AUTO -> {
                    currentId++;
                    id = convertValue(currentId, primaryKey.getField().getType());
                }
                case UUID -> id = UUID.randomUUID().toString();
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
        try {
            Path path = descriptor.getPath();
            boolean hasHeader = descriptor.hasHeader();
            List<T> entities = reader.findAll(descriptor, metadata);

            List<Row> newRows = new ArrayList<>();
            int affected = 0;

            for (T entity : entities) {
                T transformed = transformer.apply(entity);

                if (transformed == null) {
                    affected++; // deleted
                    continue;
                }

                if (!transformed.equals(entity)) {
                    affected++; // updated
                }

                newRows.add(mapper.mapToRow(transformed, metadata));
            }

            if (appendedEntities != null) {
                for (T entity : appendedEntities) {
                    newRows.add(mapper.mapToRow(entity, metadata));
                    affected++;
                }
            }

            Path tempFile = Files.createTempFile(path.getParent(), "temp-", ".csv");
            CSVFormat format = CSVFormat.DEFAULT
                    .builder()
                    .setDelimiter(descriptor.getDelimiter())
                    .build();

            try (BufferedWriter writer = Files.newBufferedWriter(tempFile);
                    CSVPrinter printer = new CSVPrinter(writer, format)) {

                if (hasHeader) {
                    printer.printRecord(metadata.getColumns().values().stream()
                            .map(ColumnMetadata::getColumnName)
                            .toList());
                }

                for (Row row : newRows) {
                    printer.printRecord(rowToCsvValues(row, metadata));
                }
            }

            Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

            return affected;

        } catch (IOException e) {
            throw new RuntimeException("Failed to rewrite CSV file atomically: " + descriptor.getPath(), e);
        }
    }

    private CsvFileDescriptor toCsvDescriptor(FileDescriptor descriptor) {
        if (!(descriptor instanceof CsvFileDescriptor csvFd)) {
            throw new IllegalArgumentException(
                    "Expected CsvFileDescriptor, got " + descriptor.getClass().getSimpleName());
        }
        return csvFd;
    }

    private <T> List<Object> rowToCsvValues(Row row, TableMetadata<T> metadata) {
        List<Object> values = new ArrayList<>();
        for (ColumnMetadata column : metadata.getColumns().values()) {
            Object val = row.get(column.getColumnName());
            values.add(val);
        }
        return values;
    }

    private <T> Object getCurrentId(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return reader.findAll(descriptor, metadata).stream()
                .filter(Objects::nonNull)
                .map(primaryKey::getValue)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
