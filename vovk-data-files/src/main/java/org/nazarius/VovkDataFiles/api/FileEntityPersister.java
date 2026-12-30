package org.nazarius.VovkDataFiles.api;

import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityPersister;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface FileEntityPersister<D extends FileDescriptor> extends EntityPersister<D> {

    <T> int delete(D descriptor, TableMetadata<T> metadata, Predicate<T> predicate);

    /** Writes a file without entities. Its directory has to exist. */
    void create(D descriptor, TableMetadata<?> metadata);

    /** Adds the columns that the file lacks. By default nothing: most formats name the columns in every row. */
    default void addMissingColumns(D descriptor, TableMetadata<?> metadata) {}
}
