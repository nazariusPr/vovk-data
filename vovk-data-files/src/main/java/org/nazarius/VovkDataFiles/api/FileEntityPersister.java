package org.nazarius.VovkDataFiles.api;

import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityPersister;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface FileEntityPersister<D extends FileDescriptor> extends EntityPersister<D> {

    <T> int delete(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);
}
