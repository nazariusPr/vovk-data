package org.nazarius.VovkDataFiles.api;

import java.util.List;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityReader;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface FileEntityReader<D extends FileDescriptor> extends EntityReader<D> {
    <T> List<T> find(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);

    <T> Row fetchRow(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);
}
