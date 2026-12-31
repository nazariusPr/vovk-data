package org.nazarius.VovkDataInMemory.engine.persister;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.setPrimaryKeyValue;
import static org.nazarius.VovkDataInMemory.utils.InMemoryUtils.requireTable;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.validator.UniqueColumns;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;
import org.nazarius.VovkDataInMemory.internal.TableLocks;

public class DefaultInMemoryEntityPersister implements InMemoryEntityPersister {
    private final EntityValidator validator;
    private final EntityMapper mapper;

    public DefaultInMemoryEntityPersister(EntityValidator validator, EntityMapper mapper) {
        this.validator = validator;
        this.mapper = mapper;
    }

    @Override
    public <T> int delete(Storage storage, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(storage, metadata, id);
    }

    @Override
    public <T> int delete(Storage storage, TableMetadata<T> metadata) {
        Table table = requireTable(storage, metadata);
        return TableLocks.withLock(table, () -> table.deleteWhere(entity -> true));
    }

    @Override
    public <T> int deleteById(Storage storage, TableMetadata<T> metadata, Object id) {
        Table table = requireTable(storage, metadata);
        return TableLocks.withLock(table, () -> table.deleteById(id));
    }

    @Override
    public <T> int deleteByIds(Storage storage, TableMetadata<T> metadata, Collection<Object> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        Table table = requireTable(storage, metadata);

        return TableLocks.withLock(table, () -> {
            int count = 0;
            for (Object id : ids) {
                count += table.deleteById(id);
            }
            return count;
        });
    }

    @Override
    public <T> int update(Storage storage, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        Table table = requireTable(storage, metadata);
        Object id = requirePrimaryKeyValue(metadata, entity);
        Row row = mapper.mapToRow(entity, metadata);

        return TableLocks.withLock(table, () -> {
            new UniqueColumns(metadata, false).requireFree(List.of(), List.of(row), table::findAll);
            return table.update(id, row);
        });
    }

    @Override
    public <T> int insert(Storage storage, TableMetadata<T> metadata, T entity) {
        List<T> entities = List.of(entity);
        return insert(storage, metadata, entities);
    }

    @Override
    public <T> int insert(Storage storage, TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }

        Table table = requireTable(storage, metadata);

        // ID generation and insertion must not interleave, or two saves get the same ID
        return TableLocks.withLock(table, () -> insertInto(table, metadata, entities));
    }

    @Override
    public void writeRows(Storage storage, TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        Table table = requireTable(storage, metadata);
        TableLocks.withLock(table, () -> {
            new UniqueColumns(metadata, false).requireFree(inserted, replaced, table::findAll);
            inserted.forEach(row -> table.insert(row.getId(), row));
            replaced.forEach(row -> table.update(row.getId(), row));
            return inserted.size() + replaced.size();
        });
    }

    private <T> int insertInto(Table table, TableMetadata<T> metadata, Collection<T> entities) {
        int count = 0;
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        // Before any entity gets a key, because a rejected one must not look saved
        entities.forEach(entity -> validator.validateOrThrow(entity, metadata));
        new UniqueColumns(metadata, false).requireFree(entities, table::findAll);

        // Only AUTO keys are numeric sequences; UUID and manual keys must not be read as numbers
        long currentId = primaryKey.getGenerationType() == GenerationType.AUTO ? getCurrentId(table) : 0L;

        for (T entity : entities) {
            Object id;
            switch (primaryKey.getGenerationType()) {
                case MANUAL -> id = requirePrimaryKeyValue(metadata, entity);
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
                setPrimaryKeyValue(metadata, entity, id);
            }

            Row row = mapper.mapToRow(entity, metadata);
            count += table.insert(id, row);
        }

        return count;
    }

    private long getCurrentId(Table table) {
        return table.findAllIds().stream()
                .filter(Objects::nonNull)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
