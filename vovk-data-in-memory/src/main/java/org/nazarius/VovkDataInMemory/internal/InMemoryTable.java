package org.nazarius.VovkDataInMemory.internal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.ListDataStore;
import org.nazarius.VovkDataInMemory.api.Table;

public class InMemoryTable implements Table {

    private final Map<Object, Row> storage;

    public InMemoryTable() {
        this.storage = new ConcurrentHashMap<>();
    }

    @Override
    public int insert(Object id, Row row) {
        if (storage.containsKey(id)) {
            throw new IllegalStateException("Duplicate id: " + id);
        }
        storage.put(id, row);
        return 1;
    }

    @Override
    public int insertAll(Map<Object, Row> rowsWithIds) {
        int count = 0;
        for (Map.Entry<Object, Row> entry : rowsWithIds.entrySet()) {
            count += insert(entry.getKey(), entry.getValue());
        }
        return count;
    }

    @Override
    public int update(Object id, Row row) {
        if (!storage.containsKey(id)) {
            return 0;
        }
        storage.put(id, row);
        return 1;
    }

    @Override
    public int delete(Row row) {
        // delete by value (linear scan)
        boolean removed = storage.values().removeIf(r -> r.equals(row));
        return removed ? 1 : 0;
    }

    @Override
    public int deleteById(Object id) {
        return storage.remove(id) != null ? 1 : 0;
    }

    @Override
    public int deleteWhere(Predicate<Row> predicate) {
        int count = 0;
        Iterator<Map.Entry<Object, Row>> it = storage.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Object, Row> entry = it.next();
            if (predicate.test(entry.getValue())) {
                it.remove();
                count++;
            }
        }
        return count;
    }

    @Override
    public Optional<Row> findById(Object id) {
        return Optional.ofNullable(storage.get(id));
    }

    @Override
    public Optional<Row> findFirst(Predicate<Row> predicate) {
        return storage.values().stream().filter(predicate).findFirst();
    }

    @Override
    public Collection<Row> findAll() {
        return new ArrayList<>(storage.values());
    }

    @Override
    public Collection<Object> findAllIds() {
        return new ArrayList<>(storage.keySet());
    }

    @Override
    public Collection<Row> findWhere(Predicate<Row> predicate) {
        List<Row> result = new ArrayList<>();
        for (Row row : storage.values()) {
            if (predicate.test(row)) {
                result.add(row);
            }
        }
        return result;
    }

    @Override
    public DataStore fetchStore() {
        return new ListDataStore(new ArrayList<>(storage.values()));
    }
}
