package org.nazarius.VovkORM.engine.manager;

import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.function.ToIntBiFunction;
import javax.sql.DataSource;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.engine.cache.L1CacheManager;
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.relation.CascadeExecutor;
import org.nazarius.VovkDataCore.engine.relation.RelationalEntityMapper;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.api.SqlEntityManager;
import org.nazarius.VovkORM.api.SqlEntityPersister;
import org.nazarius.VovkORM.api.SqlEntityReader;
import org.nazarius.VovkORM.dsl.JdbcQuery;
import org.nazarius.VovkORM.engine.persister.JdbcEntityPersister;
import org.nazarius.VovkORM.engine.reader.JdbcEntityReader;
import org.nazarius.VovkORM.engine.relation.JdbcRelationOperations;
import org.nazarius.VovkORM.engine.schema.JdbcSchema;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;
import org.nazarius.VovkORM.sql.dialect.DialectFactory;

public class JdbcEntityManager extends L1CacheManager implements SqlEntityManager {
    private final DataSource dataSource;
    private final EntityScanner scanner;
    private final SqlEntityReader reader;
    private final SqlEntityPersister persister;
    private final EntityMapper mapper;
    private final JdbcSchema schema;

    /** A manager whose tables all have to exist */
    public JdbcEntityManager(DataSource dataSource) {
        this(dataSource, SchemaMode.NONE);
    }

    /**
     * @param schemaMode whether missing tables and columns are created. This happens when an entity class is first used,
     *     together with all classes it is related to, or earlier with {@link #register}.
     */
    public JdbcEntityManager(DataSource dataSource, SchemaMode schemaMode) {
        this.dataSource = dataSource;
        try (Connection conn = dataSource.getConnection()) {
            Dialect dialect = DialectFactory.from(conn);

            EntityValidator validator = new DefaultEntityValidator();

            this.mapper = new RelationalEntityMapper(new DefaultEntityMapper(), this::findRelated);
            this.scanner = DefaultEntityScanner.getInstance();
            this.reader = new JdbcEntityReader(mapper, dialect);
            this.persister = new JdbcEntityPersister(validator, dialect);
            this.schema = new JdbcSchema(dataSource, dialect, schemaMode);

        } catch (SQLException e) {
            throw new DataAccessException("Failed to initialize Entity Manager", e);
        }
    }

    @Override
    public void register(Class<?>... entities) {
        for (Class<?> entity : entities) {
            metadataOf(entity);
        }
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return cascading((conn, cascade) -> cascade.save(metadata, List.of(entity)));
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return cascading((conn, cascade) -> cascade.save(metadata, entities));
    }

    @Override
    public <T> T findById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        Object key = cacheKey(id, metadata);

        // Check L1 cache first
        T cached = cacheGet(key, clazz);
        if (cached != null) {
            return cached;
        }

        // Load from db
        return withConnection(conn -> {
            T entity = reader.findById(conn, metadata, id);

            // Store in L1 cache
            if (entity != null) {
                cachePut(key, entity, clazz);
            }

            return entity;
        });
    }

    @Override
    public <T> AbstractQuery<T> query(Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return new JdbcQuery<>(this, metadata, clazz);
    }

    @Override
    public <T> List<T> find(String select, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.find(conn, metadata, select));
    }

    @Override
    public <T> List<T> find(Select select, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.find(conn, metadata, select));
    }

    @Override
    public <T> List<T> find(Where where, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.find(conn, metadata, where));
    }

    @Override
    public <T> Page<T> find(Where where, Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.find(conn, metadata, where, pageable));
    }

    @Override
    public Row fetchRow(Select select) {
        return withConnection(conn -> reader.fetchRow(conn, select));
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.fetchStore(conn, metadata));
    }

    @Override
    public DataStore fetchStore(Select select) {
        return withConnection(conn -> reader.fetchStore(conn, select));
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        int result = cascading((conn, cascade) -> cascade.update(metadata, entity));

        Object key = cacheKey(requirePrimaryKeyValue(metadata, entity), metadata);
        if (result > 0) {
            cachePut(key, entity, clazz);
        } else {
            cacheEvict(key, clazz);
        }

        return result;
    }

    @Override
    public int update(Update update) {
        return withConnection(conn -> {
            int result = persister.update(conn, update);
            cacheClearAll();
            return result;
        });
    }

    @Override
    public <T> int update(T entity, Where where, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> {
            try {
                return persister.update(conn, metadata, entity, where);
            } finally {
                cacheClearAll();
            }
        });
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.findAll(conn, metadata));
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        return withConnection(conn -> reader.readPage(conn, metadata, pageable));
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        if (id != null && metadata.cascades(CascadeType.REMOVE)) {
            return cascading((conn, cascade) -> cascade.delete(metadata, List.of(id)));
        }

        return withConnection(conn -> {
            int result = persister.deleteById(conn, metadata, id);

            cacheEvict(cacheKey(id, metadata), clazz);

            return result;
        });
    }

    @Override
    public <T> int deleteByIds(Collection<Object> ids, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        if (ids != null && !ids.isEmpty() && metadata.cascades(CascadeType.REMOVE)) {
            return cascading((conn, cascade) -> cascade.delete(metadata, ids));
        }

        return withConnection(conn -> {
            int result = persister.deleteByIds(conn, metadata, ids);

            for (Object id : ids) {
                cacheEvict(cacheKey(id, metadata), clazz);
            }

            return result;
        });
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        if (metadata.cascades(CascadeType.REMOVE)) {
            return deleteById(requirePrimaryKeyValue(metadata, entity), clazz);
        }

        return withConnection(conn -> {
            Object id = requirePrimaryKeyValue(metadata, entity);
            int result = persister.delete(conn, metadata, entity);

            cacheEvict(cacheKey(id, metadata), clazz);

            return result;
        });
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        if (metadata.cascades(CascadeType.REMOVE)) {
            return deleteCascading(null, metadata);
        }

        return withConnection(conn -> {
            int result = persister.delete(conn, metadata);

            cacheClear(clazz);

            return result;
        });
    }

    @Override
    public int delete(String delete) {
        return withConnection(conn -> {
            int result = persister.delete(conn, delete);
            cacheClearAll();
            return result;
        });
    }

    @Override
    public int delete(Delete delete) {
        return withConnection(conn -> {
            int result = persister.delete(conn, delete);
            cacheClearAll();
            return result;
        });
    }

    @Override
    public <T> int delete(Where where, Class<T> clazz) {
        TableMetadata<T> metadata = metadataOf(clazz);
        if (metadata.cascades(CascadeType.REMOVE)) {
            return deleteCascading(where, metadata);
        }

        return withConnection(conn -> {
            try {
                return persister.delete(conn, metadata, where);
            } finally {
                cacheClearAll();
            }
        });
    }

    // Must be called before a connection is taken, see JdbcSchema.prepare
    private <T> TableMetadata<T> metadataOf(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        schema.prepare(metadata);
        return metadata;
    }

    private <T> int deleteCascading(Where where, TableMetadata<T> metadata) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Select select = Select.select(primaryKey.getColumnNames().toArray(String[]::new))
                .from(metadata.getTableName());
        if (where != null) {
            select.where(where);
        }

        return cascading((conn, cascade) -> {
            List<Object> ids = reader.fetchStore(conn, select).rows().stream()
                    .map(primaryKey::read)
                    .toList();
            return cascade.delete(metadata, ids);
        });
    }

    private int cascading(ToIntBiFunction<Connection, CascadeExecutor> action) {
        AtomicReference<CascadeExecutor> started = new AtomicReference<>();
        try {
            return withTransaction(conn -> {
                CascadeExecutor cascade = new CascadeExecutor(new JdbcRelationOperations(conn, reader, persister));
                started.set(cascade);
                return action.applyAsInt(conn, cascade);
            });
        } catch (RuntimeException | Error e) {
            if (started.get() != null) {
                started.get().restoreKeys();
            }
            throw e;
        } finally {
            // Only after the commit: until then other threads still read, and would cache, the old state
            if (started.get() != null) {
                started.get().getRelatedClasses().forEach(this::cacheClear);
            }
        }
    }

    // For lazy entities, which are loaded after the connection that found them is closed
    private List<Row> findRelated(
            TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values) {
        return withConnection(conn -> JdbcRelationOperations.find(conn, reader, metadata, columns, column, values));
    }

    // Equal ids can arrive as different types (1 and 1L, a UUID and its text), so entries are keyed by text
    private Object cacheKey(Object id, TableMetadata<?> metadata) {
        if (id == null) {
            return null;
        }

        boolean isUuid = requirePrimaryKey(metadata).getField().getType() == UUID.class;
        return isUuid ? id.toString().toLowerCase(Locale.ROOT) : id.toString();
    }

    private <T> T withConnection(Function<Connection, T> action) {
        try (Connection conn = dataSource.getConnection()) {
            return action.apply(conn);
        } catch (SQLException e) {
            throw new DataAccessException("Failed to execute action with connection", e);
        }
    }

    private <T> T withTransaction(Function<Connection, T> action) {
        try (Connection conn = dataSource.getConnection()) {
            boolean autoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                T result = action.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException | SQLException | Error e) {
                // Errors too: restoring auto-commit below would otherwise commit the partial work
                try {
                    conn.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            } finally {
                // Pooled connections are reused, so hand them back as they came
                conn.setAutoCommit(autoCommit);
            }
        } catch (SQLException e) {
            throw new DataAccessException("Transaction failed", e);
        }
    }
}
