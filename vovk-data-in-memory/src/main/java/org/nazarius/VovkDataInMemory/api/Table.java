package org.nazarius.VovkDataInMemory.api;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;

public interface Table {

    int insert(Object id, Row row);

    int insertAll(Map<Object, Row> rowsWithIds);

    int update(Object id, Row row);

    int delete(Row row);

    int deleteById(Object id);

    int deleteWhere(Predicate<Row> predicate);

    Optional<Row> findById(Object id);

    Optional<Row> findFirst(Predicate<Row> predicate);

    Collection<Row> findAll();

    Collection<Object> findAllIds();

    Collection<Row> findWhere(Predicate<Row> predicate);

    DataStore fetchStore();

    default int count() {
        return findAll().size();
    }

    default void clear() {
        findAll().forEach(this::delete);
    }
}
