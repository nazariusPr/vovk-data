package org.nazarius.VovkDataFiles.api;

import java.util.List;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface FileEntityReader<D extends FileDescriptor> {
    <T> List<T> findAll(D descriptor, TableMetadata<T> metadata);

    <T> T findById(D descriptor, TableMetadata<T> metadata, Object id);

    <T> List<T> read(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);

    <T> Row fetchRow(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);

    <T> DataStore fetchStore(D descriptor, TableMetadata<T> metadata);
}
