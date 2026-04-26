package org.nazarius.VovkDataCore.engine.mapper;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

public class DefaultEntityMapper implements EntityMapper {

    @Override
    public <T> T mapToEntity(Row row, TableMetadata<T> metadata) {
        try {
            T instance = metadata.getClazz().getDeclaredConstructor().newInstance();

            for (ColumnMetadata column : metadata.getColumns().values()) {
                String columnName = column.getColumnName();
                Field field = column.getField();

                Object value = row.get(columnName);
                Object convertedValue = convertValue(value, field.getType());

                field.set(instance, convertedValue);
            }

            return instance;
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to map entity: " + metadata.getClazz().getSimpleName(), e);
        }
    }

    @Override
    public <T> Row mapToRow(T entity, TableMetadata<T> metadata) {
        try {
            ColumnMetadata primaryKey = metadata.getPrimaryKey();
            Object id = primaryKey.getValue(entity);
            Row row = new DataRow(id, new LinkedHashMap<>());

            for (ColumnMetadata column : metadata.getColumns().values()) {
                String columnName = column.getColumnName();
                Field field = column.getField();

                Object value = field.get(entity);
                row.put(columnName, value);
            }

            return row;
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to map entity to row: " + metadata.getClazz().getSimpleName(), e);
        }
    }
}
