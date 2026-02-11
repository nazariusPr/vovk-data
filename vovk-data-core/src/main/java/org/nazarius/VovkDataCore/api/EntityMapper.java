package org.nazarius.VovkDataCore.api;

import org.nazarius.VovkDataCore.metadata.TableMetadata;

public interface EntityMapper {
    <T> T mapToEntity(Row row, TableMetadata<T> metadata);

    <T> Row mapToRow(T entity, TableMetadata<T> metadata);
}
