package org.nazarius.VovkORM.engine.persister;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.isValidUUID;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;
import static org.nazarius.VovkORM.sql.common.Where.column;
import static org.nazarius.VovkORM.utils.JdbcUtils.withStatement;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.api.SqlEntityPersister;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Insert;
import org.nazarius.VovkORM.sql.builder.SQLBuilder;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;

public class JdbcEntityPersister implements SqlEntityPersister {
    private final EntityValidator validator;
    private final Dialect dialect;

    public JdbcEntityPersister(EntityValidator validator, Dialect dialect) {
        this.validator = validator;
        this.dialect = dialect;
    }

    @Override
    public <T> int deleteById(Connection connection, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        if (id == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        final String TABLE = metadata.getTableName();
        final String PRIMARY_KEY = primaryKey.getColumnName();

        Delete sql = Delete.delete().from(TABLE).where(column(PRIMARY_KEY).eq(id));
        return executePersistAction(connection, TABLE, sql);
    }

    @Override
    public <T> int deleteByIds(Connection connection, TableMetadata<T> metadata, Collection<Object> ids) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        if (ids == null || ids.isEmpty()) {
            throw new IllegalArgumentException(String.format(
                    "ID collection must not be null or empty for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        final String TABLE = metadata.getTableName();
        final String PRIMARY_KEY = primaryKey.getColumnName();

        Where where = column(PRIMARY_KEY).in(ids);
        Delete sql = Delete.delete().from(TABLE).where(where);

        return executePersistAction(connection, TABLE, sql);
    }

    @Override
    public <T> int delete(Connection connection, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(connection, metadata, id);
    }

    @Override
    public <T> int delete(Connection connection, TableMetadata<T> metadata) {
        Delete sql = Delete.delete().from(metadata.getTableName());

        return delete(connection, sql);
    }

    @Override
    public int delete(Connection connection, String delete) {
        return withStatement(connection, delete, stmt -> {
            try {
                return stmt.executeUpdate();
            } catch (SQLException e) {
                throw new RuntimeException("Failed to execute delete SQL", e);
            }
        });
    }

    @Override
    public int delete(Connection connection, Delete delete) {
        return executePersistAction(connection, delete.getTable(), delete);
    }

    @Override
    public <T> int delete(Connection connection, TableMetadata<T> metadata, Where where) {
        Delete sql = Delete.delete().from(metadata.getTableName()).where(where);
        return delete(connection, sql);
    }

    @Override
    public <T> int update(Connection connection, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Object id = requirePrimaryKeyValue(metadata, entity);

        Where where = Where.column(primaryKey.getColumnName()).eq(id);
        Update update = buildUpdateStatement(entity, metadata, where);
        return update(connection, update);
    }

    @Override
    public int update(Connection connection, Update update) {
        return executePersistAction(connection, update.getTable(), update);
    }

    @Override
    public <T> int update(Connection connection, TableMetadata<T> metadata, T entity, Where where) {
        validator.validateOrThrow(entity, metadata);

        Update update = buildUpdateStatement(entity, metadata, where);
        return update(connection, update);
    }

    @Override
    public <T> int insert(Connection connection, TableMetadata<T> metadata, T entity) {
        return insert(connection, metadata, List.of(entity));
    }

    @Override
    public <T> int insert(Connection connection, TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            throw new IllegalArgumentException("Entity collection must not be null or empty");
        }

        for (T entity : entities) {
            validator.validateOrThrow(entity, metadata);
        }

        Insert insert = buildInsertStatement(entities, metadata);
        return executePersistAction(connection, metadata.getTableName(), insert);
    }

    private <T> Update buildUpdateStatement(T entity, TableMetadata<T> metadata, Where where) {
        final String TABLE = metadata.getTableName();
        Update update = Update.update(TABLE);

        for (ColumnMetadata columnMetadata : metadata.getColumns().values()) {
            if (columnMetadata.isPrimaryKey()) {
                continue;
            }

            String column = columnMetadata.getColumnName();
            Object value = columnMetadata.getValue(entity);
            update.set(column, value);
        }

        if (where != null) {
            update.where(where);
        }
        return update;
    }

    private <T> Update buildUpdateStatement(T entity, TableMetadata<T> metadata) {
        return buildUpdateStatement(entity, metadata, null);
    }

    private <T> Insert buildInsertStatement(Collection<T> entities, TableMetadata<T> metadata) {
        if (entities == null || entities.isEmpty()) {
            throw new IllegalArgumentException("Entity collection must not be null or empty");
        }

        Insert insert = Insert.into(metadata.getTableName());

        GenerationType pkGeneration = GenerationType.AUTO;
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        if (primaryKey != null) {
            pkGeneration = primaryKey.getGenerationType();
        }

        for (T entity : entities) {
            Object id = null;
            LinkedHashMap<String, Object> values = new LinkedHashMap<>();
            for (ColumnMetadata columnMetadata : metadata.getColumns().values()) {
                if (columnMetadata.isPrimaryKey() && pkGeneration == GenerationType.AUTO) {
                    // Skip PK column in insert - DB generates it
                    continue;
                }

                String columnName = columnMetadata.getColumnName();
                Object value = columnMetadata.getValue(entity);

                if (columnMetadata.isPrimaryKey()) {
                    if (pkGeneration == GenerationType.UUID && !isValidUUID(value)) {
                        value = UUID.randomUUID().toString();
                    }

                    id = value;
                }

                values.put(columnName, value);
            }
            Row row = new DataRow(id, values);
            insert.values(row);
        }

        return insert;
    }

    private int executePersistAction(Connection connection, String tableName, SQLBuilder sql) {
        return withStatement(connection, sql, dialect, stmt -> {
            try {
                return stmt.executeUpdate();
            } catch (SQLException e) {
                throw new RuntimeException("Failed to execute persist action on table: " + tableName, e);
            }
        });
    }
}
