package org.nazarius.VovkDataCore.api;

import java.util.Collection;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface EntityPersister<S> {
    <T> int delete(S source, TableMetadata<T> metadata, T entity);

    <T> int delete(S source, TableMetadata<T> metadata);

    <T> int deleteById(S source, TableMetadata<T> metadata, Object id);

    <T> int deleteByIds(S source, TableMetadata<T> metadata, Collection<Object> ids);

    <T> int update(S source, TableMetadata<T> metadata, T entity);

    <T> int insert(S source, TableMetadata<T> metadata, T entity);

    <T> int insert(S source, TableMetadata<T> metadata, Collection<T> entity);
}
