package org.nazarius.VovkDataCore.api;

import java.util.Collection;
import java.util.List;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface EntityPersister<S> {
    <T> int delete(S source, TableMetadata<T> metadata, T entity);

    <T> int delete(S source, TableMetadata<T> metadata);

    <T> int deleteById(S source, TableMetadata<T> metadata, Object id);

    <T> int deleteByIds(S source, TableMetadata<T> metadata, Collection<Object> ids);

    <T> int update(S source, TableMetadata<T> metadata, T entity);

    <T> int insert(S source, TableMetadata<T> metadata, T entity);

    <T> int insert(S source, TableMetadata<T> metadata, Collection<T> entity);

    /**
     * Writes rows with the primary keys they have
     *
     * @param inserted rows that do not exist yet
     * @param replaced new values of rows that exist
     */
    void writeRows(S source, TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced);
}
