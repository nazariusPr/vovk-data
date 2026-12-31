package org.nazarius.VovkDataFiles.csv;

import java.nio.file.Path;
import java.util.Collection;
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
import org.nazarius.VovkDataFiles.api.FileEntityManager;
import org.nazarius.VovkDataFiles.api.FileRegistry;
import org.nazarius.VovkDataFiles.api.FileTransaction;

public class CsvEntityManager extends TransactionalManager<FileTransaction<CsvFileDescriptor>>
        implements FileEntityManager<CsvFileDescriptor> {

    private final EntityScanner scanner;
    private final EntityMapper mapper;
    private final CsvEntityReader reader;
    private final CsvEntityPersister persister;
    private final RelationOperations relations;

    private final FileRegistry<CsvFileDescriptor> files;

    /** A manager whose files all have to exist and to be registered */
    public CsvEntityManager() {
        this(null, SchemaMode.NONE);
    }

    /**
     * A manager that keeps every entity in a file of this directory, named after its table: {@code users.csv}.
     * Whatever is missing is created, including the directory, see {@link SchemaMode#UPDATE}. The files have a header and are separated by commas.
     *
     * <p>A file with another name or layout can still be registered.
     */
    public CsvEntityManager(Path directory) {
        this(directory, SchemaMode.UPDATE);
    }

    /** @param directory may be null if every file is registered */
    public CsvEntityManager(Path directory, SchemaMode schemaMode) {
        EntityValidator validator = new DefaultEntityValidator();

        this.mapper = new RelationalEntityMapper(new DefaultEntityMapper(), this::findRelated);
        this.reader = new CsvEntityReader(mapper);
        this.persister = new CsvEntityPersister(validator, this.reader, mapper);
        this.scanner = DefaultEntityScanner.getInstance();
        this.relations = new StoreRelationOperations<>(reader, persister, this::descriptorFor);
        this.files =
                new FileRegistry<>("CSV", directory, schemaMode, path -> new CsvFileDescriptor(path, true), persister);
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        return cascading(cascade -> cascade.save(scanner.scan(clazz), List.of(entity)));
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        return cascading(cascade -> cascade.save(scanner.scan(clazz), entities));
    }

    public <T> T findById(Object id, Class<T> clazz) {
        T cached = cacheGet(id, clazz);
        if (cached != null) {
            return cached;
        }

        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        T entity = reader.findById(descriptor, metadata, id);

        if (entity != null) {
            cachePut(id, entity, clazz);
        }

        return entity;
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.findAll(descriptor, metadata);
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.readPage(descriptor, metadata, pageable);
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
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        if (id != null && metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, List.of(id)));
        }

        int result = persister.deleteById(descriptor, metadata, id);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteByIds(Collection<Object> ids, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        if (metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, ids));
        }

        int result = persister.deleteByIds(descriptor, metadata, ids);

        for (Object id : ids) {
            cacheEvict(id, clazz);
        }

        return result;
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        Object id = metadata.getPrimaryKey().getValue(entity);
        if (id != null && metadata.cascades(CascadeType.REMOVE)) {
            return cascading(cascade -> cascade.delete(metadata, List.of(id)));
        }

        int result = persister.delete(descriptor, metadata, entity);

        cacheEvict(id, clazz);

        return result;
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        if (metadata.cascades(CascadeType.REMOVE)) {
            List<Object> ids = reader.fetchStore(descriptor, metadata).rows().stream()
                    .map(Row::getId)
                    .toList();
            return cascading(cascade -> cascade.delete(metadata, ids));
        }

        int result = persister.delete(descriptor, metadata);

        cacheClear(clazz);

        return result;
    }

    @Override
    public <T> int delete(Predicate<T> predicate, Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        if (metadata.cascades(CascadeType.REMOVE)) {
            List<Object> ids = reader.find(descriptor, metadata, predicate).stream()
                    .map(metadata.getPrimaryKey()::getValue)
                    .toList();
            return cascading(cascade -> cascade.delete(metadata, ids));
        }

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
        CsvFileDescriptor descriptor = descriptorFor(clazz);

        return reader.fetchRow(descriptor, metadata, predicate);
    }

    @Override
    public <T> boolean register(CsvFileDescriptor descriptor, Class<T> clazz) {
        files.register(descriptor, clazz);
        return true;
    }

    @Override
    public <T> boolean unregister(Class<T> clazz) {
        boolean removed = files.unregister(clazz);
        // Entities cached from the old file must not be served for the next one
        cacheClear(clazz);
        return removed;
    }

    private int cascading(ToIntFunction<CascadeExecutor> action) {
        return cascade(relations, action);
    }

    @Override
    protected <R> R withOperations(Function<RelationOperations, R> action) {
        return action.apply(relations);
    }

    @Override
    protected FileTransaction<CsvFileDescriptor> openScope() {
        return new FileTransaction<>(
                (descriptor, path) -> new CsvFileDescriptor(path, descriptor.hasHeader(), descriptor.getDelimiter()));
    }

    private List<Row> findRelated(
            TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values) {
        return relations.find(metadata, columns, column, values);
    }

    private <T> CsvFileDescriptor descriptorFor(Class<T> clazz) {
        CsvFileDescriptor descriptor = files.find(scanner.scan(clazz));
        FileTransaction<CsvFileDescriptor> transaction = currentScope();
        return transaction == null ? descriptor : transaction.workingCopy(descriptor);
    }
}
