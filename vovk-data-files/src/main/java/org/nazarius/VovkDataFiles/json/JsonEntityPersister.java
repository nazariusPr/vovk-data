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
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileDescriptor;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;
import org.nazarius.VovkDataFiles.api.FileLocks;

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
    public <T> int deleteByIds(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<Object> ids) {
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
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return delete(descriptor, metadata, (Predicate<T>) entity -> true);
    }

    @Override
    public <T> int delete(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteWithDelete(descriptor, metadata, predicate);
    }

    @Override
    public <T> int update(JsonFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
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

    private <T> int insertLocked(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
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

    private <T> int rewriteWithAppend(
            JsonFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        return rewriteJsonAtomically(descriptor, metadata, Function.identity(), entities);
    }

    private <T> int rewriteWithReplace(
            JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> matcher, T replacement) {
        return rewriteJsonAtomically(descriptor, metadata, entity -> matcher.test(entity) ? replacement : entity, null);
    }

    private <T> int rewriteWithDelete(
            JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteJsonAtomically(descriptor, metadata, entity -> predicate.test(entity) ? null : entity, null);
    }

    private <T> int rewriteJsonAtomically(
            JsonFileDescriptor descriptor,
            TableMetadata<T> metadata,
            Function<T, T> transformer,
            Collection<T> appendedEntities) {
        return FileLocks.withLock(
                descriptor.getPath(), () -> rewriteJson(descriptor, metadata, transformer, appendedEntities));
    }

    private <T> int rewriteJson(
            JsonFileDescriptor descriptor,
            TableMetadata<T> metadata,
            Function<T, T> transformer,
            Collection<T> appendedEntities) {
        try {
            Path path = descriptor.getPath();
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

            Path tempFile = Files.createTempFile(path.getParent(), "temp-", ".json");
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

            return affected;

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
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return reader.findAll(descriptor, metadata).stream()
                .map(primaryKey::getValue)
                .collect(Collectors.toCollection(HashSet::new));
    }

    private <T> long getCurrentId(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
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
