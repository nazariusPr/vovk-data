package org.nazarius.VovkDataFiles.json;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.validator.UniqueColumns;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;
import org.nazarius.VovkDataFiles.api.FileLocks;
import org.nazarius.VovkDataFiles.api.FileValues;
import org.nazarius.VovkDataFiles.api.RowChange;

public class JsonEntityPersister implements FileEntityPersister<JsonFileDescriptor> {
    private final EntityValidator validator;
    private final JsonEntityReader reader;
    private final EntityMapper mapper;
    private final ObjectMapper objectMapper;

    public JsonEntityPersister(EntityValidator validator, JsonEntityReader reader, EntityMapper mapper) {
        this.validator = validator;
        this.reader = reader;
        this.mapper = mapper;
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public <T> int deleteById(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        requirePrimaryKey(metadata);

        if (id == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        return rewrite(descriptor, metadata, RowChange.delete(row -> id.equals(row.getId())));
    }

    @Override
    public <T> int deleteByIds(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<Object> ids) {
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
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return rewrite(descriptor, metadata, RowChange.delete(row -> true));
    }

    @Override
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewrite(descriptor, metadata, RowChange.deleteEntities(mapper, metadata, predicate));
    }

    @Override
    public <T> int update(JsonFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        requirePrimaryKeyValue(metadata, entity);
        List<Row> replaced = List.of(mapper.mapToRow(entity, metadata));
        return rewrite(
                descriptor, metadata, RowChange.replace(replaced, List.of(), new UniqueColumns(metadata, false)));
    }

    @Override
    public <T> int insert(JsonFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        List<T> entities = List.of(entity);
        return insert(descriptor, metadata, entities);
    }

    @Override
    public <T> int insert(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }

        return FileLocks.withLock(descriptor.getPath(), () -> insertLocked(descriptor, metadata, entities));
    }

    @Override
    public void writeRows(
            JsonFileDescriptor descriptor, TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        FileValues.requireReadable(inserted, metadata);
        FileValues.requireReadable(replaced, metadata);

        rewrite(
                descriptor,
                metadata,
                RowChange.replace(replaced, inserted, new UniqueColumns(metadata, false)),
                inserted);
    }

    @Override
    public void create(JsonFileDescriptor descriptor, TableMetadata<?> metadata) {
        write(descriptor, metadata, List.of());
    }

    private <T> int insertLocked(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        // Before any entity gets a key, because a rejected one must not look saved
        entities.forEach(entity -> validator.validateOrThrow(entity, metadata));
        new UniqueColumns(metadata, false).requireFree(entities, () -> reader.fetchStore(descriptor, metadata)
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

    private <T> int rewrite(JsonFileDescriptor descriptor, TableMetadata<T> metadata, RowChange change) {
        return rewrite(descriptor, metadata, change, List.of());
    }

    private <T> int rewrite(
            JsonFileDescriptor descriptor, TableMetadata<T> metadata, RowChange change, List<Row> appendedRows) {
        return FileLocks.withLock(descriptor.getPath(), () -> rewriteJson(descriptor, metadata, change, appendedRows));
    }

    private <T> int rewriteJson(
            JsonFileDescriptor descriptor, TableMetadata<T> metadata, RowChange change, List<Row> appendedRows) {
        List<Row> rows = reader.fetchStore(descriptor, metadata).rows();
        List<Row> changedRows = change.apply(rows);

        List<Row> newRows = new ArrayList<>();
        int affected = 0;

        for (int i = 0; i < rows.size(); i++) {
            Row row = changedRows.get(i);
            if (row != rows.get(i)) {
                affected++; // deleted or updated
            }
            if (row != null) {
                newRows.add(row);
            }
        }

        for (Row row : appendedRows) {
            newRows.add(row);
            affected++;
        }

        write(descriptor, metadata, newRows);
        return affected;
    }

    private void write(JsonFileDescriptor descriptor, TableMetadata<?> metadata, List<Row> newRows) {
        Path path = descriptor.getPath();
        try {
            Path tempFile = Files.createTempFile(path.toAbsolutePath().getParent(), "temp-", ".json");
            try {
                ArrayNode arrayNode = objectMapper.createArrayNode();

                for (Row row : newRows) {
                    ObjectNode rowNode = objectMapper.createObjectNode();
                    for (ColumnMetadata column : metadata.getColumns().values()) {
                        Object val = row.get(column.getColumnName());
                        if (val != null) {
                            rowNode.put(column.getColumnName(), val.toString());
                        } else {
                            rowNode.putNull(column.getColumnName());
                        }
                    }
                    arrayNode.add(rowNode);
                }

                String arrayProperty = descriptor.getArrayPropertyName();
                if (arrayProperty != null) {
                    ObjectNode rootNode = objectMapper.createObjectNode();
                    rootNode.set(arrayProperty, arrayNode);
                    objectMapper.writeValue(tempFile.toFile(), rootNode);
                } else {
                    objectMapper.writeValue(tempFile.toFile(), arrayNode);
                }

                Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                // Already gone after a successful move
                Files.deleteIfExists(tempFile);
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to rewrite JSON file atomically: " + descriptor.getPath(), e);
        }
    }

    private JsonFileDescriptor toJsonDescriptor(FileDescriptor descriptor) {
        if (!(descriptor instanceof JsonFileDescriptor jsonFd)) {
            throw new IllegalArgumentException(
                    "Expected JsonFileDescriptor, got " + descriptor.getClass().getSimpleName());
        }
        return jsonFd;
    }

    private <T> Set<Object> getExistingIds(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return reader.fetchStore(descriptor, metadata).rows().stream()
                .map(Row::getId)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private <T> long getCurrentId(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return reader.fetchStore(descriptor, metadata).rows().stream()
                .map(Row::getId)
                .filter(Objects::nonNull)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
