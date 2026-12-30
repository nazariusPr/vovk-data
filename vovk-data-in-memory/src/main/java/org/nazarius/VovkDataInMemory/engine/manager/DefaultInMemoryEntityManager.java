package org.nazarius.VovkDataInMemory.engine.manager;

import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.dsl.DataStoreQuery;
import org.nazarius.VovkDataCore.engine.cache.L1CacheManager;
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityManager;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityReader;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.engine.persister.DefaultInMemoryEntityPersister;
import org.nazarius.VovkDataInMemory.engine.reader.DefaultInMemoryEntityReader;

public class DefaultInMemoryEntityManager extends L1CacheManager implements InMemoryEntityManager {

    private final InMemoryEntityReader reader;
    private final InMemoryEntityPersister persister;
    private final EntityScanner scanner;
    private final EntityMapper mapper;
    private final Storage storage;

    public DefaultInMemoryEntityManager(Storage storage) {
        EntityValidator validator = new DefaultEntityValidator();

        this.mapper = new DefaultEntityMapper();
        this.scanner = DefaultEntityScanner.getInstance();
        this.reader = new DefaultInMemoryEntityReader(mapper);
        this.persister = new DefaultInMemoryEntityPersister(validator, mapper);
        this.storage = storage;
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return persister.insert(storage, metadata, entity);
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return persister.insert(storage, metadata, entities);
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        int result = persister.update(storage, metadata, entity);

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
        return reader.readPage(storage, metadata, pageable);
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.findAll(storage, metadata);
    }

    @Override
    public <T> T findById(Object id, Class<T> clazz) {
        T cached = cacheGet(id, clazz);
        if (cached != null) {
            return cached;
        }

        TableMetadata<T> metadata = scanner.scan(clazz);
        T entity = reader.findById(storage, metadata, id);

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
        return reader.fetchStore(storage, metadata);
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        int result = persister.deleteById(storage, metadata, id);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteByIds(Collection<Object> ids, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        int result = persister.deleteByIds(storage, metadata, ids);

        for (Object id : ids) {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        Object id = metadata.getPrimaryKey().getValue(entity);

        int result = persister.delete(storage, metadata, entity);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        int result = persister.delete(storage, metadata);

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
        persister.insert(storage, metadata, entities);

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
        List<Object> ids = reader.find(storage, metadata, predicate).stream()
                .map(metadata.getPrimaryKey()::getValue)
                .toList();

        return deleteByIds(ids, clazz);
    }

    @Override
    public <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        // Mapped back from the entity, so that changing the result does not change the stored row
        return reader.find(storage, metadata, predicate).stream()
                .findFirst()
                .map(entity -> mapper.mapToRow(entity, metadata))
                .orElse(null);
    }

    public Storage getStorage() {
        return storage;
    }
}
