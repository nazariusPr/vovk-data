package org.nazarius.VovkORM.engine.reader;

import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkORM.sql.builder.Select.select;
import static org.nazarius.VovkORM.sql.common.Where.column;
import static org.nazarius.VovkORM.utils.JdbcUtils.withStatement;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.mapper.ListDataStore;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortDirection;
import org.nazarius.VovkDataCore.utils.SortField;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.api.SqlEntityReader;
import org.nazarius.VovkORM.dsl.DslTranslator;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.common.Column;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;

public class JdbcEntityReader implements SqlEntityReader {
    private final EntityMapper mapper;
    private final Dialect dialect;

    public JdbcEntityReader(EntityMapper mapper, Dialect dialect) {
        this.mapper = mapper;
        this.dialect = dialect;
    }

    @Override
    public <T> List<T> findAll(Connection connection, TableMetadata<T> metadata) {
        final String TABLE = metadata.getTableName();
        final String[] COLUMNS = getColumnNames(metadata);

        Select sql = select(COLUMNS).from(TABLE);
        return executeSelect(connection, metadata, sql);
    }

    @Override
    public <T> Page<T> readPage(Connection connection, TableMetadata<T> metadata, Pageable pageable) {
        return find(connection, metadata, null, pageable);
    }

    @Override
    public <T> T findById(Connection connection, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        final String TABLE = metadata.getTableName();
        final String[] COLUMNS = getColumnNames(metadata);
        final String PRIMARY_KEY = primaryKey.getColumnName();

        Select sql = select(COLUMNS).from(TABLE).where(column(PRIMARY_KEY).eq(id));

        return withStatement(connection, sql, dialect, stmt -> {
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                Row row = toRow(rs, metadata);
                T entity = mapper.mapToEntity(row, metadata);

                if (rs.next()) {
                    throw new IllegalStateException(
                            String.format("Expected one result but found multiple for ID: %s in table: %s", id, TABLE));
                }

                return entity;
            } catch (SQLException e) {
                throw new DataAccessException("Failed to read from table: " + TABLE, e);
            }
        });
    }

    @Override
    public <T> List<T> find(Connection connection, TableMetadata<T> metadata, String sql) {
        return executeSelect(connection, metadata, sql);
    }

    @Override
    public <T> List<T> find(Connection connection, TableMetadata<T> metadata, Select select) {
        return executeSelect(connection, metadata, select);
    }

    @Override
    public <T> List<T> find(Connection connection, TableMetadata<T> metadata, Where where) {
        final String TABLE = metadata.getTableName();
        final String[] COLUMNS = getColumnNames(metadata);

        Select sql = select(COLUMNS).from(TABLE).where(where);

        return executeSelect(connection, metadata, sql);
    }

    @Override
    public <T> Page<T> find(Connection connection, TableMetadata<T> metadata, Where where, Pageable pageable) {
        if (pageable == null) {
            throw new IllegalArgumentException("Pageable must not be null");
        }

        final String TABLE = metadata.getTableName();
        final String[] COLUMNS = getColumnNames(metadata);

        long totalElems = countAll(connection, metadata, where);

        long page = pageable.getPage();
        long pageSize = pageable.getSize();
        long totalPages = (long) Math.ceil((double) totalElems / pageSize);

        Select sql = select(COLUMNS).from(TABLE);
        if (where != null) {
            sql.where(where);
        }

        sql = getPaginatedSelect(sql, pageable, metadata);

        List<T> elems = executeSelect(connection, metadata, sql);

        return new Page<>(elems, page, totalElems, totalPages);
    }

    @Override
    public Row fetchRow(Connection connection, Select select) {
        return withStatement(connection, select, dialect, stmt -> {
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return toRow(rs, null);
                }
                return null;
            } catch (SQLException e) {
                throw new DataAccessException("Failed to fetch row from table: " + select.getTable(), e);
            }
        });
    }

    @Override
    public <T> DataStore fetchStore(Connection connection, TableMetadata<T> metadata) {
        final String TABLE = metadata.getTableName();
        final String[] COLUMNS = getColumnNames(metadata);

        Select sql = select(COLUMNS).from(TABLE);
        return fetchStore(connection, sql);
    }

    @Override
    public DataStore fetchStore(Connection connection, Select select) {
        return withStatement(connection, select, dialect, stmt -> {
            try (ResultSet rs = stmt.executeQuery()) {
                List<Row> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(toRow(rs, null));
                }
                return new ListDataStore(rows);
            } catch (SQLException e) {
                throw new DataAccessException("Failed to fetch data store from table: " + select.getTable(), e);
            }
        });
    }

    private <T> Row toRow(ResultSet rs, TableMetadata<T> metadata) {
        try {
            ResultSetMetaData meta = rs.getMetaData();
            int columnCount = meta.getColumnCount();
            Object id = null;
            LinkedHashMap<String, Object> values = new LinkedHashMap<>();

            String pkName = null;
            if (metadata != null && metadata.getPrimaryKey() != null) {
                pkName = metadata.getPrimaryKey().getColumnName();
            }

            for (int i = 1; i <= columnCount; i++) {
                String columnName = meta.getColumnLabel(i);
                Object value = rs.getObject(i);
                values.put(columnName, value);

                if (columnName.equalsIgnoreCase(pkName)) {
                    id = value;
                }
            }

            return new DataRow(id, values);

        } catch (SQLException e) {
            throw new DataAccessException("Failed to read row from ResultSet", e);
        }
    }

    private String[] getColumnNames(TableMetadata<?> metadata) {
        return metadata.getColumns().values().stream()
                .map(ColumnMetadata::getColumnName)
                .toArray(String[]::new);
    }

    private Select getPaginatedSelect(Select select, Pageable pageable, TableMetadata<?> metadata) {
        if (pageable == null) {
            return select;
        }

        final long LIMIT = pageable.getSize();
        final long OFFSET = pageable.getPage() * LIMIT;

        select = select.limit(LIMIT).offset(OFFSET);

        if (pageable.getSort() != null && !pageable.getSort().isEmpty()) {
            // ORDER BY cannot be parameterized, so only known column names may reach the SQL
            SortField[] ORDER_BY = pageable.getSort().stream()
                    .map(sort -> new SortField(
                            DslTranslator.resolveColumn(sort.getField(), metadata),
                            sort.getDirection() == null ? SortDirection.ASC : sort.getDirection()))
                    .toArray(SortField[]::new);
            select = select.orderBy(ORDER_BY);
        }

        return select;
    }

    private <T> long countAll(Connection connection, TableMetadata<T> metadata, Where where) {
        final String TABLE = metadata.getTableName();
        final Column COLUMN = Column.name("*").count();

        Select sql = select(COLUMN).from(TABLE);

        if (where != null) {
            sql.where(where);
        }

        return withStatement(connection, sql, dialect, stmt -> {
            try (ResultSet rs = stmt.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            } catch (SQLException e) {
                throw new DataAccessException("Failed to count rows", e);
            }
        });
    }

    private <T> List<T> executeSelect(Connection connection, TableMetadata<T> metadata, String sql) {
        return withStatement(connection, sql, stmt -> readEntities(stmt, metadata));
    }

    private <T> List<T> executeSelect(Connection connection, TableMetadata<T> metadata, Select select) {
        return withStatement(connection, select, dialect, stmt -> readEntities(stmt, metadata));
    }

    private <T> List<T> readEntities(PreparedStatement stmt, TableMetadata<T> metadata) {
        try (ResultSet rs = stmt.executeQuery()) {
            List<T> results = new ArrayList<>();
            while (rs.next()) {
                Row row = toRow(rs, metadata);
                T entity = mapper.mapToEntity(row, metadata);
                results.add(entity);
            }
            return results;
        } catch (SQLException e) {
            throw new DataAccessException("Failed to read entities from table: " + metadata.getTableName(), e);
        }
    }
}
