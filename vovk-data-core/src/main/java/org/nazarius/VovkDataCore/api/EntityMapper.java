package org.nazarius.VovkDataCore.api;

import java.util.ArrayList;
import java.util.List;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface EntityMapper {
    <T> T mapToEntity(Row row, TableMetadata<T> metadata);

    /** Maps rows that were read together, which allows related entities to be fetched together as well */
    default <T> List<T> mapToEntities(List<Row> rows, TableMetadata<T> metadata) {
        List<T> entities = new ArrayList<>(rows.size());
        for (Row row : rows) {
            entities.add(mapToEntity(row, metadata));
        }
        return entities;
    }

    <T> Row mapToRow(T entity, TableMetadata<T> metadata);
}
