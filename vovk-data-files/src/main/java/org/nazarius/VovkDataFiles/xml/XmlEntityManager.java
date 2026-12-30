package org.nazarius.VovkDataFiles.xml;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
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
import org.nazarius.VovkDataFiles.api.FileEntityManager;

public class XmlEntityManager extends L1CacheManager implements FileEntityManager<XmlFileDescriptor> {

    private final EntityScanner scanner;
    private final EntityMapper mapper;
    private final XmlEntityReader reader;
    private final XmlEntityPersister persister;

    private final Map<Class<?>, XmlFileDescriptor> registeredFiles = new ConcurrentHashMap<>();

    public XmlEntityManager() {
        EntityValidator validator = new DefaultEntityValidator();

        this.mapper = new DefaultEntityMapper();
        this.reader = new XmlEntityReader(mapper);
        this.persister = new XmlEntityPersister(validator, this.reader, mapper);
        this.scanner = DefaultEntityScanner.getInstance();
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return persister.insert(descriptor, metadata, entity);
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return persister.insert(descriptor, metadata, entities);
    }

    public <T> T findById(Object id, Class<T> clazz) {
        T cached = cacheGet(id, clazz);
        if (cached != null) {
            return cached;
        }

        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        T entity = reader.findById(descriptor, metadata, id);

        if (entity != null) {
            cachePut(id, entity, clazz);
        }

        return entity;
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return reader.findAll(descriptor, metadata);
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return reader.readPage(descriptor, metadata, pageable);
    }

    public <T> List<T> read(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return reader.find(descriptor, metadata, predicate);
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return reader.fetchStore(descriptor, metadata);
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        int result = persister.update(descriptor, metadata, entity);

        Object id = metadata.getPrimaryKey().getValue(entity);
        if (result > 0) {
            cachePut(id, entity, clazz);
        } else {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        int result = persister.deleteById(descriptor, metadata, id);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteByIds(Collection<Object> ids, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        int result = persister.deleteByIds(descriptor, metadata, ids);

        for (Object id : ids) {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        Object id = metadata.getPrimaryKey().getValue(entity);
        int result = persister.delete(descriptor, metadata, entity);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        int result = persister.delete(descriptor, metadata);

        cacheClear(clazz);

        return result;
    }

    @Override
    public <T> int delete(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        int result = persister.delete(descriptor, metadata, predicate);

        cacheClear(clazz);

        return result;
    }

    @Override
    public <T> AbstractQuery<T> query(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return new DataStoreQuery<>(this, mapper, metadata, clazz);
    }

    @Override
    public <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        XmlFileDescriptor descriptor = descriptorFor(clazz);

        return reader.fetchRow(descriptor, metadata, predicate);
    }

    @Override
    public <T> boolean register(XmlFileDescriptor descriptor, Class<T> clazz) {
        XmlFileDescriptor existing = registeredFiles.putIfAbsent(clazz, descriptor);
        if (existing != null) {
            throw new IllegalStateException("XML file already registered for " + clazz.getSimpleName());
        }
        return true;
    }

    @Override
    public <T> boolean unregister(Class<T> clazz) {
        XmlFileDescriptor removed = registeredFiles.remove(clazz);
        // Entities cached from the old file must not be served for the next one
        cacheClear(clazz);
        return removed != null;
    }

    private <T> XmlFileDescriptor descriptorFor(Class<T> clazz) {
        XmlFileDescriptor descriptor = registeredFiles.get(clazz);
        if (descriptor == null) {
            throw new IllegalStateException("No XML file registered for " + clazz.getSimpleName());
        }
        return descriptor;
    }
}
