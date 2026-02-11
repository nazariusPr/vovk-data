package org.nazarius.VovkDataCore.api;

import java.util.List;

public interface DataStore extends Iterable<Row> {
    int size();

    Row get(int index);

    List<Row> rows();

    default boolean isEmpty() {
        return size() == 0;
    }

    default boolean isNotEmpty() {
        return !isEmpty();
    }
}
