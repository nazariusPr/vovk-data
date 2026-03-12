package org.nazarius.VovkDataInMemory.engine.manager;

import java.util.Collection;
import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.api.EntityValidator;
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

public class DefaultInMemoryEntityManager implements InMemoryEntityManager {
    private InMemoryEntityReader reader;
    private InMemoryEntityPersister persister;
    private EntityScanner scanner;
    private Storage storage;

    public DefaultInMemoryEntityManager(Storage storage) {
        EntityMapper mapper = new DefaultEntityMapper();
        EntityValidator validator = new DefaultEntityValidator();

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
        return persister.update(storage, metadata, entity);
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
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.findById(storage, metadata, id);
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return reader.fetchStore(storage, metadata);
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return persister.deleteById(storage, metadata, id);
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return persister.delete(storage, metadata, entity);
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return persister.delete(storage, metadata);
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
    public <T> boolean unregister(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        String tableName = metadata.getTableName();

        if (!storage.hasTable(tableName)) {
            throw new IllegalStateException("Table is not registered for " + clazz.getSimpleName());
        }

        storage.unregisterTable(tableName);
        return true;
    }

    public void setReader(InMemoryEntityReader reader) {
        this.reader = reader;
    }

    public void setPersister(InMemoryEntityPersister persister) {
        this.persister = persister;
    }

    public void setScanner(EntityScanner scanner) {
        this.scanner = scanner;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Storage getStorage() {
        return storage;
    }
}
