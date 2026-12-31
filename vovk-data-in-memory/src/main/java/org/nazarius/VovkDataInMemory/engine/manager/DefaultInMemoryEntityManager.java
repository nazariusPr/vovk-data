package org.nazarius.VovkDataInMemory.engine.manager;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.dsl.DataStoreQuery;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.relation.CascadeExecutor;
import org.nazarius.VovkDataCore.engine.relation.RelationOperations;
import org.nazarius.VovkDataCore.engine.relation.RelationalEntityMapper;
import org.nazarius.VovkDataCore.engine.relation.StoreRelationOperations;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.transaction.TransactionalManager;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityManager;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityReader;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.engine.persister.DefaultInMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.engine.reader.DefaultInMemoryEntityReader;
import org.nazarius.VovkDataInMemory.internal.StorageTransaction;

public class DefaultInMemoryEntityManager extends TransactionalManager<StorageTransaction>
        implements InMemoryEntityManager {

    private final InMemoryEntityReader reader;
    private final InMemoryEntityPersister persister;
    private final EntityScanner scanner;
    private final EntityMapper mapper;
    private final Storage storage;
    private final RelationOperations relations;
    private final SchemaMode schemaMode;

    /** A manager whose tables all have to be registered */
    public DefaultInMemoryEntityManager(Storage storage) {
        this(storage, SchemaMode.NONE);
    }

    /**
     * @param schemaMode whether a table that is not registered is created on first use. Tables have no fixed columns, so
     *     {@link SchemaMode#CREATE_MISSING} and {@link SchemaMode#UPDATE} do the same.
     */
    public DefaultInMemoryEntityManager(Storage storage, SchemaMode schemaMode) {
        EntityValidator validator = new DefaultEntityValidator();

        this.mapper = new RelationalEntityMapper(new DefaultEntityMapper(), this::findRelated);
        this.scanner = DefaultEntityScanner.getInstance();
        this.reader = new DefaultInMemoryEntityReader(mapper);
        this.persister = new DefaultInMemoryEntityPersister(validator, mapper);
        this.storage = storage;
        this.schemaMode = schemaMode;
        this.relations = new StoreRelationOperations<>(reader, persister, this::storageFor);
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        return cascading(cascade -> cascade.save(scanner.scan(clazz), List.of(entity)));
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        return cascading(cascade -> cascade.save(scanner.scan(clazz), entities));
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        int result = cascading(cascade -> cascade.update(metadata, entity));

        Object id = metadata.getPrimaryKey().getValue(entity);
        if (result > 0) {
            cachePut(id, entity, clazz);
        } else {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.readPage(storageFor(clazz), metadata, pageable);
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.findAll(storageFor(clazz), metadata);
    }

    @Override
    public <T> T findById(Object id, Class<T> clazz) {
        T cached = cacheGet(id, clazz);
        if (cached != null) {
            return cached;
        }

        TableMetadata<T> metadata = scanner.scan(clazz);
        T entity = reader.findById(storageFor(clazz), metadata, id);

        if (entity != null) {
            cachePut(id, entity, clazz);
        }

        return entity;
    }

    @Override
    public <T> AbstractQuery<T> query(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return new DataStoreQuery<>(this, mapper, metadata, clazz);
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.fetchStore(storageFor(clazz), metadata);
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        if (id != null && metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, List.of(id)));
        }

        int result = persister.deleteById(storageFor(clazz), metadata, id);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteByIds(Collection<Object> ids, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        if (metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, ids));
        }

        int result = persister.deleteByIds(storageFor(clazz), metadata, ids);

        for (Object id : ids) {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        Object id = metadata.getPrimaryKey().getValue(entity);

        if (id != null && metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, List.of(id)));
        }

        int result = persister.delete(storageFor(clazz), metadata, entity);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        if (metadata.cascades(CascadeType.REMOVE)) {
            List<Object> ids = reader.fetchStore(storageFor(clazz), metadata).rows().stream()
                    .map(Row::getId)
                    .toList();
            return cascading(cascade -> cascade.delete(metadata, ids));
        }

        int result = persister.delete(storageFor(clazz), metadata);

        cacheClear(clazz);

        return result;
    }

    @Override
    public <T> boolean register(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        String tableName = metadata.getTableName();

        if (storage.hasTable(tableName)) {
            throw new IllegalStateException("Table already registered for " + clazz.getSimpleName());
        }

        storage.registerTable(tableName);
        return true;
    }

    @Override
    public <T> boolean register(Collection<T> entities, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        String tableName = metadata.getTableName();

        if (storage.hasTable(tableName)) {
            throw new IllegalStateException("Table already registered for " + clazz.getSimpleName());
        }

        storage.registerTable(tableName);
        cascading(cascade -> cascade.save(metadata, entities));

        for (T entity : entities) {
            Object id = metadata.getPrimaryKey().getValue(entity);
            cachePut(id, entity, clazz);
        }

        return true;
    }

    @Override
    public <T> boolean unregister(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        String tableName = metadata.getTableName();

        if (!storage.hasTable(tableName)) {
            throw new IllegalStateException("Table is not registered for " + clazz.getSimpleName());
        }

        storage.unregisterTable(tableName);
        cacheClear(clazz);

        return true;
    }

    @Override
    public <T> int deleteWhere(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        List<Object> ids = reader.find(storageFor(clazz), metadata, predicate).stream()
                .map(metadata.getPrimaryKey()::getValue)
                .toList();

        return deleteByIds(ids, clazz);
    }

    @Override
    public <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        Row row = reader.fetchRow(storageFor(clazz), metadata, predicate);
        // Copied, so that changing the result does not change the stored row
        return row == null ? null : new DataRow(row.getId(), new LinkedHashMap<>(row.values()));
    }

    private Storage storageFor(Class<?> clazz) {
        String tableName = scanner.scan(clazz).getTableName();
        if (schemaMode != SchemaMode.NONE && !storage.hasTable(tableName)) {
            storage.registerTable(tableName);
        }
        StorageTransaction transaction = currentScope();
        return transaction == null ? storage : transaction;
    }

    @Override
    protected StorageTransaction openScope() {
        return new StorageTransaction(storage);
    }

    private int cascading(ToIntFunction<CascadeExecutor> action) {
        return cascade(relations, action);
    }

    @Override
    protected <R> R withOperations(Function<RelationOperations, R> action) {
        return action.apply(relations);
    }

    private List<Row> findRelated(
            TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values) {
        return relations.find(metadata, columns, column, values);
    }

    public Storage getStorage() {
        return storage;
    }
}
