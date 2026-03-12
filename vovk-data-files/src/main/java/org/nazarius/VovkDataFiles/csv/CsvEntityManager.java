package org.nazarius.VovkDataFiles.csv;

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
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataFiles.api.FileEntityManager;

public class CsvEntityManager implements FileEntityManager<CsvFileDescriptor> {
    private EntityScanner scanner;
    private CsvEntityReader reader;
    private CsvEntityPersister persister;

    private final Map<Class<?>, CsvFileDescriptor> registeredFiles = new ConcurrentHashMap<>();

    public CsvEntityManager() {
        EntityMapper mapper = new DefaultEntityMapper();
        EntityValidator validator = new DefaultEntityValidator();

        this.reader = new CsvEntityReader(mapper);
        this.persister = new CsvEntityPersister(validator, this.reader, mapper);
        this.scanner = DefaultEntityScanner.getInstance();
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.insert(descriptor, metadata, entity);
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.insert(descriptor, metadata, entities);
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.update(descriptor, metadata, entity);
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.readPage(descriptor, metadata, pageable);
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.findAll(descriptor, metadata);
    }

    public <T> T findById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.findById(descriptor, metadata, id);
    }

    public <T> List<T> read(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.find(descriptor, metadata, predicate);
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.fetchStore(descriptor, metadata);
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.delete(descriptor, metadata, entity);
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.delete(descriptor, metadata);
    }

    @Override
    public <T> int delete(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return persister.delete(descriptor, metadata, predicate);
    }

    @Override
    public <T> Row fetchRow(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.fetchRow(descriptor, metadata, predicate);
    }

    @Override
    public <T> boolean register(CsvFileDescriptor descriptor, Class<T> clazz) {
        CsvFileDescriptor existing = registeredFiles.putIfAbsent(clazz, descriptor);
        if (existing != null) {
            throw new IllegalStateException("CSV file already registered for " + clazz.getSimpleName());
        }
        return true;
    }

    @Override
    public <T> boolean unregister(Class<T> clazz) {
        CsvFileDescriptor removed = registeredFiles.remove(clazz);
        return removed != null;
    }

    public void setScanner(EntityScanner scanner) {
        this.scanner = scanner;
    }

    public void setReader(CsvEntityReader reader) {
        this.reader = reader;
    }

    public void setPersister(CsvEntityPersister persister) {
        this.persister = persister;
    }

    private <T> CsvFileDescriptor descriptorFor(Class<T> clazz) {
        CsvFileDescriptor descriptor = registeredFiles.get(clazz);
        if (descriptor == null) {
            throw new IllegalStateException("No CSV file registered for " + clazz.getSimpleName());
        }
        return descriptor;
    }
}
