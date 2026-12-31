package org.nazarius.VovkORM.engine.persister;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.GeneralUtils.isValidUUID;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.setPrimaryKeyValue;
import static org.nazarius.VovkORM.utils.JdbcUtils.bind;
import static org.nazarius.VovkORM.utils.JdbcUtils.withStatement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.api.SqlEntityPersister;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Insert;
import org.nazarius.VovkORM.sql.builder.SQLBuilder;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.builder.SqlStatement;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;
import org.nazarius.VovkORM.utils.KeyConditions;

public class JdbcEntityPersister implements SqlEntityPersister {
    private static final int BATCH_SIZE = 500;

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

        Delete sql = Delete.delete().from(TABLE).where(KeyConditions.eq(primaryKey, id));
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

        Where where = KeyConditions.in(primaryKey, ids);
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
                throw new DataAccessException("Failed to execute delete SQL", e);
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

        Where where = KeyConditions.eq(primaryKey, id);
        if (metadata.getColumns().values().stream().allMatch(ColumnMetadata::isPrimaryKey)) {
            // Nothing to set, as in a table that only links two others
            return exists(connection, metadata, where) ? 1 : 0;
        }

        Update update = buildUpdateStatement(entity, metadata, where);
        return update(connection, update);
    }

    private boolean exists(Connection connection, TableMetadata<?> metadata, Where where) {
        String[] columns = requirePrimaryKey(metadata).getColumnNames().toArray(String[]::new);
        Select select = Select.select(columns).from(metadata.getTableName()).where(where);

        return withStatement(connection, select, dialect, stmt -> {
            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            } catch (SQLException e) {
                throw new DataAccessException("Failed to read from table: " + metadata.getTableName(), e);
            }
        });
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
            if (metadata.getPrimaryKey() instanceof CompositeKeyMetadata) {
                requirePrimaryKeyValue(metadata, entity);
            }
        }

        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        if (primaryKey != null && primaryKey.getGenerationType() == GenerationType.AUTO) {
            return insertReturningKeys(connection, metadata, primaryKey, entities);
        }

        Insert insert = buildInsertStatement(entities, metadata);
        return executePersistAction(connection, metadata.getTableName(), insert);
    }

    @Override
    public void writeRows(Connection connection, TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        final String TABLE = metadata.getTableName();
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        executeBatches(connection, TABLE, inserted, row -> Insert.into(TABLE).values(row));
        // A table that only links two others has nothing to replace
        if (!metadata.getColumns().values().stream().allMatch(ColumnMetadata::isPrimaryKey)) {
            executeBatches(connection, TABLE, replaced, row -> buildUpdateStatement(row, metadata));
        }

        if (primaryKey.getGenerationType() == GenerationType.AUTO) {
            long greatest = inserted.stream()
                    .map(primaryKey::read)
                    .mapToLong(key -> key instanceof Number number ? number.longValue() : 0L)
                    .max()
                    .orElse(0L);
            if (greatest > 0) {
                skipKeys(connection, TABLE, primaryKey.getColumnName(), greatest);
            }
        }
    }

    // The database does not notice keys that it has not generated itself, and would generate them again
    private void skipKeys(Connection connection, String table, String column, long greatest) {
        try {
            dialect.skipKeys(connection, table, column, greatest);
        } catch (SQLException e) {
            throw new DataAccessException(
                    "Failed to make the database generate keys after " + greatest + " for " + table + "." + column, e);
        }
    }

    // In the order of the rows. Those without the same nulls have different statements
    private void executeBatches(
            Connection connection, String table, List<Row> rows, Function<Row, SQLBuilder> toStatement) {
        List<SqlStatement> statements = rows.stream()
                .map(row -> toStatement.apply(row).toStatement(dialect))
                .toList();

        int next = 0;
        while (next < statements.size()) {
            String sql = statements.get(next).sql();
            try (PreparedStatement batch = connection.prepareStatement(sql)) {
                int end = Math.min(next + BATCH_SIZE, statements.size());
                while (next < end && statements.get(next).sql().equals(sql)) {
                    bind(batch, statements.get(next).parameters(), dialect);
                    batch.addBatch();
                    next++;
                }
                batch.executeBatch();
            } catch (SQLException e) {
                throw new DataAccessException("Failed to write rows to table: " + table, e);
            }
        }
    }

    // One row per statement: drivers do not reliably report every key of a multi-row insert
    private <T> int insertReturningKeys(
            Connection connection, TableMetadata<T> metadata, ColumnMetadata primaryKey, Collection<T> entities) {
        final String keyColumn = primaryKey.getColumnName();
        List<Object> keys = new ArrayList<>(entities.size());
        int affected = 0;

        for (T entity : entities) {
            SqlStatement insert =
                    buildInsertStatement(List.of(entity), metadata).toStatement(dialect);

            try (PreparedStatement stmt = dialect.prepareReturningKey(connection, insert.sql(), keyColumn)) {
                bind(stmt, insert.parameters(), dialect);
                affected += stmt.executeUpdate();
                keys.add(readGeneratedKey(stmt, keyColumn));
            } catch (SQLException e) {
                throw new DataAccessException("Failed to insert into table: " + metadata.getTableName(), e);
            }
        }

        // Entities are touched only once every row has been inserted
        int index = 0;
        for (T entity : entities) {
            Object key = keys.get(index++);
            if (key != null) {
                setPrimaryKeyValue(
                        metadata,
                        entity,
                        convertValue(key, primaryKey.getField().getType()));
            }
        }

        return affected;
    }

    private Object readGeneratedKey(PreparedStatement stmt, String keyColumn) throws SQLException {
        try (ResultSet keys = stmt.getGeneratedKeys()) {
            if (!keys.next()) {
                return null;
            }

            ResultSetMetaData meta = keys.getMetaData();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                if (meta.getColumnLabel(i).equalsIgnoreCase(keyColumn)) {
                    return keys.getObject(i);
                }
            }
            return meta.getColumnCount() == 1 ? keys.getObject(1) : null;
        }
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

    private Update buildUpdateStatement(Row row, TableMetadata<?> metadata) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Update update = Update.update(metadata.getTableName()).where(KeyConditions.eq(primaryKey, row.getId()));
        for (ColumnMetadata column : metadata.getColumns().values()) {
            if (!column.isPrimaryKey()) {
                update.set(column.getColumnName(), row.get(column.getColumnName()));
            }
        }
        return update;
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
                    if (pkGeneration == GenerationType.UUID && !(value instanceof UUID) && !isValidUUID(value)) {
                        value = convertValue(
                                UUID.randomUUID().toString(),
                                columnMetadata.getField().getType());
                        setPrimaryKeyValue(metadata, entity, value);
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
                throw new DataAccessException("Failed to execute persist action on table: " + tableName, e);
            }
        });
    }
}
