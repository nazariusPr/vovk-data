package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;
import java.util.Optional;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface Table {
    <T> TableMetadata<T> getMetadata();

    int insert(Row row);

    int insertAll(Collection<Row> rows);

    int update(Row row);

    int deleteById(Object id);

    int delete(Row row);

    Optional<Row> findById(Object id);

    Collection<Row> findAll();

    Collection<Row> findWhere(Predicate<Row> predicate);

    DataStore fetchStore();

    default int count() {
        return findAll().size();
    }

    default void clear() {
        findAll().forEach(this::delete);
    }
}
