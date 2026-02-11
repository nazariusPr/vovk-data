package org.nazarius.VovkDataFiles.api;

import java.util.Collection;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface FileEntityPersister<D extends FileDescriptor> {
    <T> int deleteById(D descriptor, TableMetadata<T> metadata, Object id);

    <T> int delete(D descriptor, TableMetadata<T> metadata, T entity);

    <T> int delete(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);

    <T> int update(D descriptor, TableMetadata<T> metadata, T entity);

    <T> int insert(D descriptor, TableMetadata<T> metadata, T entity);

    <T> int insert(D descriptor, TableMetadata<T> metadata, Collection<T> entity);
}
