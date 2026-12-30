package org.nazarius.VovkORM.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkORM.sql.common.Where;

/** Conditions on a primary or foreign key, which may have several columns */
public final class KeyConditions {
    private KeyConditions() {}

    public static Where eq(ColumnMetadata key, Object value) {
        List<String> names = key.getColumnNames();
        List<Object> values = key.split(value);

        Where where = Where.column(names.getFirst()).eq(values.getFirst());
        for (int i = 1; i < names.size(); i++) {
            where.and(names.get(i)).eq(values.get(i));
        }
        return where;
    }

    public static Where in(ColumnMetadata key, Collection<?> values) {
        List<String> names = key.getColumnNames();
        if (names.size() == 1) {
            return Where.column(names.getFirst()).in(values);
        }

        // (a, b) IN ((?, ?), (?, ?))
        String placeholders = "(" + String.join(", ", Collections.nCopies(names.size(), "?")) + ")";
        List<Object> parameters = new ArrayList<>();
        values.forEach(value -> parameters.addAll(key.split(value)));

        String list = String.join(", ", Collections.nCopies(values.size(), placeholders));
        return Where.raw("(" + String.join(", ", names) + ") IN (" + list + ")", parameters);
    }
}
