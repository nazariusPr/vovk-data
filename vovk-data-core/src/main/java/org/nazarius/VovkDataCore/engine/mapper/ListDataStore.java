package org.nazarius.VovkDataCore.engine.mapper;

import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.Row;

public class ListDataStore implements DataStore {
    private final List<Row> rows;

    public ListDataStore(List<Row> rows) {
        this.rows = rows;
    }

    @Override
    public int size() {
        return rows.size();
    }

    @Override
    public Row get(int index) {
        return rows.get(index);
    }

    @Override
    public List<Row> rows() {
        return Collections.unmodifiableList(rows);
    }

    @Override
    public Iterator<Row> iterator() {
        return rows.iterator();
    }
}
