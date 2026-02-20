package org.nazarius.VovkDataCore.api;

import java.util.List;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

public interface EntityReader<S> {
    <T> List<T> findAll(S source, TableMetadata<T> metadata);

    <T> T findById(S source, TableMetadata<T> metadata, Object id);

    <T> Page<T> readPage(S source, TableMetadata<T> metadata, Pageable pageable);

    <T> DataStore fetchStore(S source, TableMetadata<T> metadata);
}
