package org.nazarius.VovkORM.engine.schema;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.enums.SchemaMode;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.GeneralUtils;
import org.nazarius.VovkORM.api.DataAccessException;
import org.nazarius.VovkORM.sql.dialect.Dialect;

/**
 * Creates the tables that entities need and adds missing columns, as far as the {@link SchemaMode} allows. Tables and
 * columns that exist are never changed or dropped.
 */
public class JdbcSchema {
    private final DataSource dataSource;
    private final Dialect dialect;
    private final SchemaMode mode;
    private final Set<Class<?>> prepared = ConcurrentHashMap.newKeySet();

    public JdbcSchema(DataSource dataSource, Dialect dialect, SchemaMode mode) {
        this.dataSource = dataSource;
        this.dialect = dialect;
        this.mode = mode;
    }

    /**
     * Prepares the table of an entity and of all entities related to it, once. This must not be called while a
     * transaction is open: it uses a connection of its own, and in some databases changing a table commits.
     */
    public void prepare(TableMetadata<?> metadata) {
        if (mode == SchemaMode.NONE || prepared.contains(metadata.getClazz())) {
            return;
        }

        synchronized (this) {
            if (prepared.contains(metadata.getClazz())) {
                return;
            }

            try (Connection connection = dataSource.getConnection()) {
                boolean autoCommit = connection.getAutoCommit();
                connection.setAutoCommit(true);
                try {
                    Preparation preparation = new Preparation(connection, null);
                    preparation.visit(metadata);
                    preparation.addPostponedForeignKeys();
                    prepared.addAll(preparation.ready);
                } finally {
                    connection.setAutoCommit(autoCommit);
                }
            } catch (SQLException e) {
                throw new DataAccessException("Failed to prepare table: " + metadata.getTableName(), e);
            }
        }
    }

    /**
     * Checks that the tables are ready, for an entity that is first used while a transaction is open. Creating them now
     * could commit the transaction, or wait forever for a table that it has locked.
     */
    public void requirePrepared(TableMetadata<?> metadata, Connection transaction) {
        // Not synchronized: a thread that creates tables may itself be waiting for this transaction
        if (mode == SchemaMode.NONE || prepared.contains(metadata.getClazz())) {
            return;
        }
        Preparation preparation = new Preparation(transaction, metadata.getClazz());
        preparation.visit(metadata);
        prepared.addAll(preparation.ready);
    }

    private class Preparation {
        private final Connection connection;
        // Set if nothing may be changed, because a transaction is open
        private final Class<?> usedInTransaction;
        private final Set<Class<?>> visited = new HashSet<>();
        private final Set<Class<?>> ready = new HashSet<>();
        // Tables that refer to each other cannot all be created with their foreign keys
        private final List<String> postponedForeignKeys = new ArrayList<>();

        Preparation(Connection connection, Class<?> usedInTransaction) {
            this.connection = connection;
            this.usedInTransaction = usedInTransaction;
        }

        void visit(TableMetadata<?> metadata) {
            if (prepared.contains(metadata.getClazz()) || !visited.add(metadata.getClazz())) {
                return;
            }

            // A foreign key needs the table it refers to
            for (RelationMetadata relation : metadata.getRelations()) {
                if (relation.isOwner()) {
                    visit(relation.getTarget());
                }
            }

            createOrUpdate(metadata);
            ready.add(metadata.getClazz());

            for (RelationMetadata relation : metadata.getRelations()) {
                if (!relation.isOwner()) {
                    visit(relation.getTarget());
                }
            }
        }

        void addPostponedForeignKeys() {
            postponedForeignKeys.forEach(this::execute);
        }

        private void createOrUpdate(TableMetadata<?> metadata) {
            Set<String> existing = findColumns(metadata.getTableName());

            if (existing == null) {
                try {
                    create(metadata);
                    return;
                } catch (DataAccessException e) {
                    // Another application may have created it at the same moment
                    existing = findColumns(metadata.getTableName());
                    if (existing == null) {
                        throw e;
                    }
                }
            }

            if (mode == SchemaMode.UPDATE) {
                addMissingColumns(metadata, existing);
            }
        }

        private void create(TableMetadata<?> metadata) {
            Map<String, RelationMetadata> foreignKeys = findForeignKeys(metadata);
            List<String> definitions = new ArrayList<>();
            List<String> postponed = new ArrayList<>();

            for (ColumnMetadata column : metadata.getColumns().values()) {
                RelationMetadata relation = foreignKeys.get(normalize(column.getColumnName()));
                String definition = define(metadata, column, relation, false);

                if (relation != null && canReferTo(relation, metadata)) {
                    definition += references(relation);
                } else if (relation != null) {
                    postponed.add(addForeignKey(metadata, column, relation));
                }
                definitions.add(definition);
            }
            if (metadata.getPrimaryKey() instanceof CompositeKeyMetadata key) {
                definitions.add("PRIMARY KEY (" + String.join(", ", key.getColumnNames()) + ")");
            }

            execute("CREATE TABLE " + metadata.getTableName() + " (" + String.join(", ", definitions) + ")");
            postponedForeignKeys.addAll(postponed);
        }

        private void addMissingColumns(TableMetadata<?> metadata, Set<String> existing) {
            Map<String, RelationMetadata> foreignKeys = findForeignKeys(metadata);

            for (ColumnMetadata column : metadata.getColumns().values()) {
                String name = normalize(column.getColumnName());
                if (existing.contains(name)) {
                    continue;
                }
                if (column.isPrimaryKey()) {
                    throw new IllegalStateException("Table " + metadata.getTableName() + " has no primary key column "
                            + column.getColumnName() + ", and it cannot be added to an existing table");
                }

                RelationMetadata relation = foreignKeys.get(name);
                String definition = define(metadata, column, relation, true);
                if (relation != null && canReferTo(relation, metadata)) {
                    definition += references(relation);
                }

                try {
                    execute("ALTER TABLE " + metadata.getTableName() + " ADD " + definition);
                } catch (DataAccessException e) {
                    Set<String> current = findColumns(metadata.getTableName());
                    if (current == null || !current.contains(name)) {
                        throw e;
                    }
                    continue;
                }
                if (relation != null && !canReferTo(relation, metadata)) {
                    postponedForeignKeys.add(addForeignKey(metadata, column, relation));
                }
            }
        }

        private boolean canReferTo(RelationMetadata relation, TableMetadata<?> from) {
            Class<?> target = relation.getTarget().getClazz();
            return target == from.getClazz() || prepared.contains(target) || ready.contains(target);
        }

        /** Lower-case names of the columns of a table, or null if there is no such table */
        private Set<String> findColumns(String table) {
            Savepoint savepoint = usedInTransaction == null ? null : setSavepoint();
            // Unlike the driver's metadata, a query finds the table by the same rules as all later queries
            try (Statement statement = connection.createStatement();
                    ResultSet rs = statement.executeQuery("SELECT * FROM " + table + " WHERE 1 = 0")) {
                ResultSetMetaData meta = rs.getMetaData();
                Set<String> columns = new HashSet<>();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    columns.add(normalize(meta.getColumnName(i)));
                }
                return columns;
            } catch (SQLException e) {
                if (savepoint != null) {
                    // PostgreSQL would reject everything else in the transaction after an error
                    rollbackTo(savepoint);
                }
                // Class 42 is a wrong name or syntax; anything else, such as a lost connection, says nothing
                if (e.getSQLState() != null && e.getSQLState().startsWith("42")) {
                    return null;
                }
                throw new DataAccessException("Failed to read the columns of table: " + table, e);
            }
        }

        private Savepoint setSavepoint() {
            try {
                return connection.setSavepoint();
            } catch (SQLException e) {
                throw new DataAccessException("Failed to set a savepoint", e);
            }
        }

        private void rollbackTo(Savepoint savepoint) {
            try {
                connection.rollback(savepoint);
            } catch (SQLException e) {
                throw new DataAccessException("Failed to return to a savepoint", e);
            }
        }

        private void execute(String sql) {
            if (usedInTransaction != null) {
                throw new IllegalStateException("The tables of " + usedInTransaction.getSimpleName()
                        + " have to be created or updated, but not in the middle of a transaction. Call register("
                        + usedInTransaction.getSimpleName() + ".class) before it. Needed: " + sql);
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            } catch (SQLException e) {
                throw new DataAccessException("Failed to change the schema: " + sql, e);
            }
        }
    }

    private String define(
            TableMetadata<?> metadata, ColumnMetadata column, RelationMetadata relation, boolean addedLater) {
        // A foreign key has to look like the key it refers to
        ColumnMetadata source = relation == null ? column : relation.getTarget().getPrimaryKey();
        String type = dialect.getColumnType(source.getType(), source.getLength());
        String description =
                metadata.getClazz().getSimpleName() + "." + column.getField().getName();
        if (type == null) {
            throw new IllegalStateException("Cannot create a column for " + description + ": type "
                    + source.getType().getSimpleName() + " is not supported. Create the table "
                    + metadata.getTableName() + " yourself");
        }

        StringBuilder sql =
                new StringBuilder(column.getColumnName()).append(" ").append(type);

        if (column == metadata.getPrimaryKey()) {
            if (column.getGenerationType() == GenerationType.AUTO) {
                requireNumber(column.getType(), description);
                sql.append(" GENERATED BY DEFAULT AS IDENTITY");
            }
            return sql.append(" PRIMARY KEY").toString();
        }

        // A primitive field cannot hold null, but a foreign key belongs to an object field, which can
        boolean primitive = relation == null && column.getType().isPrimitive();
        if (primitive && addedLater) {
            sql.append(" DEFAULT ").append(dialect.getLiteral(GeneralUtils.defaultIfPrimitive(null, column.getType())));
        }
        // Rows that are already there have no value for a new column, so only one with a default can be required
        if (primitive || (!column.isNullable() && !addedLater)) {
            sql.append(" NOT NULL");
        }
        if (column.isUnique()) {
            sql.append(" UNIQUE");
        }
        return sql.toString();
    }

    private static void requireNumber(Class<?> type, String description) {
        if (!Set.of(Long.class, long.class, Integer.class, int.class, Short.class, short.class)
                .contains(type)) {
            throw new IllegalStateException("Primary key " + description + " of type " + type.getSimpleName()
                    + " cannot be generated by the database. Use GenerationType.UUID or GenerationType.MANUAL");
        }
    }

    private static String addForeignKey(TableMetadata<?> metadata, ColumnMetadata column, RelationMetadata relation) {
        return "ALTER TABLE " + metadata.getTableName() + " ADD FOREIGN KEY (" + column.getColumnName() + ")"
                + references(relation);
    }

    private static String references(RelationMetadata relation) {
        TableMetadata<?> target = relation.getTarget();
        return " REFERENCES " + target.getTableName() + " ("
                + target.getPrimaryKey().getColumnName() + ")";
    }

    // By column, because a foreign key can also be a part of the primary key
    private static Map<String, RelationMetadata> findForeignKeys(TableMetadata<?> metadata) {
        Map<String, RelationMetadata> foreignKeys = new HashMap<>();
        for (RelationMetadata relation : metadata.getRelations()) {
            if (relation.isOwner()) {
                foreignKeys.put(normalize(relation.getJoinColumn().getColumnName()), relation);
            }
        }
        return foreignKeys;
    }

    private static String normalize(String column) {
        return column.replace("\"", "").toLowerCase(Locale.ROOT);
    }
}
