package org.nazarius.VovkORM.engine.manager;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.function.Function;
import javax.sql.DataSource;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DefaultEntityMapper;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.engine.validator.DefaultEntityValidator;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkORM.api.SqlEntityManager;
import org.nazarius.VovkORM.api.SqlEntityPersister;
import org.nazarius.VovkORM.api.SqlEntityReader;
import org.nazarius.VovkORM.engine.persister.JdbcEntityPersister;
import org.nazarius.VovkORM.engine.reader.JdbcEntityReader;
import org.nazarius.VovkORM.sql.builder.Delete;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.builder.Update;
import org.nazarius.VovkORM.sql.common.Where;
import org.nazarius.VovkORM.sql.dialect.Dialect;
import org.nazarius.VovkORM.sql.dialect.DialectFactory;

// TO DO : enhance exception handling
public class JdbcEntityManager implements SqlEntityManager {
    private final DataSource dataSource;
    private EntityScanner scanner;
    private SqlEntityReader reader;
    private SqlEntityPersister persister;

    public JdbcEntityManager(DataSource dataSource) {
        this.dataSource = dataSource;
        try (Connection conn = dataSource.getConnection()) {
            Dialect dialect = DialectFactory.from(conn);

            EntityMapper mapper = new DefaultEntityMapper();
            EntityValidator validator = new DefaultEntityValidator();

            this.scanner = DefaultEntityScanner.getInstance();
            this.reader = new JdbcEntityReader(mapper, dialect);
            this.persister = new JdbcEntityPersister(validator, dialect);

        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize Entity Manager", e);
        }
    }

    @Override
    public <T> int save(T entity, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.insert(conn, metadata, entity);
        });
    }

    @Override
    public <T> int saveAll(Collection<T> entities, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.insert(conn, metadata, entities);
        });
    }

    @Override
    public <T> T findById(Object id, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.findById(conn, metadata, id);
        });
    }

    @Override
    public <T> List<T> find(String select, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.find(conn, metadata, select);
        });
    }

    @Override
    public <T> List<T> find(Select select, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.find(conn, metadata, select);
        });
    }

    @Override
    public <T> List<T> find(Where where, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.find(conn, metadata, where);
        });
    }

    @Override
    public <T> Page<T> find(Where where, Pageable pageable, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.find(conn, metadata, where, pageable);
        });
    }

    @Override
    public Row fetchRow(Select select) {
        return withConnection(conn -> reader.fetchRow(conn, select));
    }

    @Override
    public <T> DataStore fetchStore(Class<T> clazz) {
        TableMetadata<T> metadata = scanner.scan(clazz);
        return withConnection(conn -> reader.fetchStore(conn, metadata));
    }

    @Override
    public DataStore fetchStore(Select select) {
        return withConnection(conn -> reader.fetchStore(conn, select));
    }

    @Override
    public <T> int update(T entity, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.update(conn, metadata, entity);
        });
    }

    @Override
    public int update(Update update) {
        return withConnection(conn -> persister.update(conn, update));
    }

    @Override
    public <T> int update(T entity, Where where, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.update(conn, metadata, entity, where);
        });
    }

    @Override
    public <T> List<T> findAll(Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.findAll(conn, metadata);
        });
    }

    @Override
    public <T> Page<T> readPage(Pageable pageable, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return reader.readPage(conn, metadata, pageable);
        });
    }

    @Override
    public <T> int deleteById(Object id, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.deleteById(conn, metadata, id);
        });
    }

    @Override
    public <T> int delete(T entity, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.delete(conn, metadata, entity);
        });
    }

    @Override
    public <T> int deleteAll(Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.delete(conn, metadata);
        });
    }

    @Override
    public int delete(String delete) {
        return withConnection(conn -> persister.delete(conn, delete));
    }

    @Override
    public int delete(Delete delete) {
        return withConnection(conn -> persister.delete(conn, delete));
    }

    @Override
    public <T> int delete(Where where, Class<T> clazz) {
        return withConnection(conn -> {
            TableMetadata<T> metadata = scanner.scan(clazz);
            return persister.delete(conn, metadata, where);
        });
    }

    public void setScanner(EntityScanner scanner) {
        this.scanner = scanner;
    }

    public void setReader(SqlEntityReader reader) {
        this.reader = reader;
    }

    public void setPersister(SqlEntityPersister persister) {
        this.persister = persister;
    }

    private <T> T withConnection(Function<Connection, T> action) {
        try (Connection conn = dataSource.getConnection()) {
            return action.apply(conn);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to execute action with connection", e);
        }
    }

    private <T> T withTransaction(Function<Connection, T> action) {
        try (Connection conn = dataSource.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T result = action.apply(conn);
                conn.commit();
                return result;
            } catch (RuntimeException | SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException("Transaction failed", e);
        }
    }
}
