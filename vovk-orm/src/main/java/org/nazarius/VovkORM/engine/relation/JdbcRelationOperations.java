package org.nazarius.VovkORM.engine.relation;

import java.sql.Connection;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.relation.RelationOperations;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkORM.api.SqlEntityPersister;
import org.nazarius.VovkORM.api.SqlEntityReader;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.utils.KeyConditions;

/** Relationships within one connection, and therefore within its transaction */
public class JdbcRelationOperations implements RelationOperations {
    // Databases limit the length of an IN list, Oracle to 1000
    private static final int MAX_VALUES = 500;

    private final Connection connection;
    private final SqlEntityReader reader;
    private final SqlEntityPersister persister;

    public JdbcRelationOperations(Connection connection, SqlEntityReader reader, SqlEntityPersister persister) {
        this.connection = connection;
        this.reader = reader;
        this.persister = persister;
    }

    @Override
    public List<Row> find(
            TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values) {
        return find(connection, reader, metadata, columns, column, values);
    }

    public static List<Row> find(
            Connection connection,
            SqlEntityReader reader,
            TableMetadata<?> metadata,
            Collection<String> columns,
            ColumnMetadata column,
            Collection<?> values) {
        List<Row> rows = new ArrayList<>();
        for (List<?> part : split(values)) {
            Select select = Select.select(columns.toArray(String[]::new))
                    .from(metadata.getTableName())
                    .where(KeyConditions.in(column, part));
            rows.addAll(reader.fetchStore(connection, select).rows());
        }
        return rows;
    }

    @Override
    public <T> int insert(TableMetadata<T> metadata, Collection<T> entities) {
        return persister.insert(connection, metadata, entities);
    }

    @Override
    public <T> int update(TableMetadata<T> metadata, T entity) {
        return persister.update(connection, metadata, entity);
    }

    @Override
    public <T> int deleteByIds(TableMetadata<T> metadata, Collection<Object> ids) {
        int deleted = 0;
        for (List<Object> part : split(ids)) {
            deleted += persister.deleteByIds(connection, metadata, part);
        }
        return deleted;
    }

    @Override
    public void writeRows(TableMetadata<?> metadata, List<Row> inserted, List<Row> replaced) {
        persister.writeRows(connection, metadata, inserted, replaced);
    }

    private static <V> List<List<V>> split(Collection<V> values) {
        List<V> all = new ArrayList<>(values);
        List<List<V>> parts = new ArrayList<>();
        for (int from = 0; from < all.size(); from += MAX_VALUES) {
            parts.add(all.subList(from, Math.min(from + MAX_VALUES, all.size())));
        }
        return parts;
    }
}
