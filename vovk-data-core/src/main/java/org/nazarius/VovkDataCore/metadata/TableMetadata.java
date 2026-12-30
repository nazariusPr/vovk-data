package org.nazarius.VovkDataCore.metadata;

import java.util.List;
import java.util.Map;
import org.nazarius.VovkDataCore.enums.CascadeType;

public class TableMetadata<T> {

    private final String tableName;

    // The key in this map is the Java field name (not the SQL column name).
    // Use ColumnMetadata#getColumnName() to obtain the actual database column name.
    private final Map<String, ColumnMetadata> columns;
    private final List<RelationMetadata> relations;
    private final ColumnMetadata primaryKey;
    private final Class<T> clazz;

    public TableMetadata(String tableName, Map<String, ColumnMetadata> columns, Class<T> clazz) {
        this(tableName, columns, List.of(), findPrimaryKey(columns), clazz);
    }

    public TableMetadata(
            String tableName,
            Map<String, ColumnMetadata> columns,
            List<RelationMetadata> relations,
            ColumnMetadata primaryKey,
            Class<T> clazz) {
        this.tableName = tableName;
        this.columns = columns;
        this.relations = relations;
        this.primaryKey = primaryKey;
        this.clazz = clazz;
    }

    public Class<T> getClazz() {
        return clazz;
    }

    public String getTableName() {
        return tableName;
    }

    public Map<String, ColumnMetadata> getColumns() {
        return columns;
    }

    /** Relationships to other entities. The foreign keys of owned ones are also among the columns. */
    public List<RelationMetadata> getRelations() {
        return relations;
    }

    /** Whether the operation has to be passed on to any related entity */
    public boolean cascades(CascadeType type) {
        return relations.stream().anyMatch(relation -> relation.cascades(type));
    }

    /**
     * The primary key, or null. A composite one is a {@link CompositeKeyMetadata}, which is not among the columns
     * itself, only its parts are.
     */
    public ColumnMetadata getPrimaryKey() {
        return primaryKey;
    }

    private static ColumnMetadata findPrimaryKey(Map<String, ColumnMetadata> columns) {
        return columns.values().stream()
                .filter(ColumnMetadata::isPrimaryKey)
                .findFirst()
                .orElse(null);
    }

    public ColumnMetadata getColumnMetadata(String columnName) {
        return columns.values().stream()
                .filter(c -> c.getColumnName().equalsIgnoreCase(columnName))
                .findFirst()
                .orElse(null);
    }

    @Override
    public String toString() {
        return "TableMetadata{"
                + "clazz="
                + clazz.getSimpleName()
                + ", tableName='"
                + tableName
                + ", columns="
                + columns.keySet()
                + '}';
    }
}
