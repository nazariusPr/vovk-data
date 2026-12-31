package org.nazarius.VovkDataCore.engine.relation;

import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.api.EntityPersister;
import org.nazarius.VovkDataCore.api.EntityReader;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** Relationships in storages without a query language of their own, where rows are filtered in memory */
public class StoreRelationOperations<S> implements RelationOperations {
    private final EntityReader<S> reader;
    private final EntityPersister<S> persister;
    private final Function<Class<?>, S> sources;

    /** @param sources finds the place where entities of a class are stored */
    public StoreRelationOperations(
            EntityReader<S> reader, EntityPersister<S> persister, Function<Class<?>, S> sources) {
        this.reader = reader;
        this.persister = persister;
        this.sources = sources;
    }

    @Override
    public List<Row> find(
            TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values) {
        Collection<?> wanted = values.stream().collect(Collectors.toSet());

        return reader.fetchStore(sources.apply(metadata.getClazz()), metadata).rows().stream()
                .filter(row -> {
                    Object value = column.read(row);
                    return value != null && wanted.contains(value);
                })
                .toList();
    }

    @Override
    public <T> int insert(TableMetadata<T> metadata, Collection<T> entities) {
        return persister.insert(sources.apply(metadata.getClazz()), metadata, entities);
    }

    @Override
    public <T> int update(TableMetadata<T> metadata, T entity) {
        return persister.update(sources.apply(metadata.getClazz()), metadata, entity);
    }

    @Override
    public <T> int deleteByIds(TableMetadata<T> metadata, Collection<Object> ids) {
        return persister.deleteByIds(sources.apply(metadata.getClazz()), metadata, ids);
    }

    @Override
    public void writeRows(TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        persister.writeRows(sources.apply(metadata.getClazz()), metadata, inserted, replaced);
    }
}
