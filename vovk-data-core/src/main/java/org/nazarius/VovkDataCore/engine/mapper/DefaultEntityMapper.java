package org.nazarius.VovkDataCore.engine.mapper;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;
import org.nazarius.VovkDataCore.metadata.KeyPartMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** Maps the columns of an entity. Relationships are left empty, see RelationalEntityMapper. */
public class DefaultEntityMapper implements EntityMapper {

    @Override
    public <T> T mapToEntity(Row row, TableMetadata<T> metadata) {
        try {
            T instance = metadata.getClazz().getDeclaredConstructor().newInstance();

            for (ColumnMetadata column : metadata.getColumns().values()) {
                if (column instanceof JoinColumnMetadata || column instanceof KeyPartMetadata) {
                    continue;
                }

                String columnName = column.getColumnName();
                Field field = column.getField();

                Object value = row.get(columnName);
                Object convertedValue = convertValue(value, field.getType());

                field.set(instance, convertedValue);
            }

            if (metadata.getPrimaryKey() instanceof CompositeKeyMetadata key) {
                key.getField().set(instance, key.read(row));
            }

            // An initial value in the class must not pass for a related entity
            for (RelationMetadata relation : metadata.getRelations()) {
                relation.setRelated(instance, null);
            }

            return instance;
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to map entity: " + metadata.getClazz().getSimpleName(), e);
        }
    }

    @Override
    public <T> Row mapToRow(T entity, TableMetadata<T> metadata) {
        Object id = requirePrimaryKey(metadata).getValue(entity);
        Row row = new DataRow(id, new LinkedHashMap<>());

        for (ColumnMetadata column : metadata.getColumns().values()) {
            row.put(column.getColumnName(), column.getValue(entity));
        }

        return row;
    }
}
