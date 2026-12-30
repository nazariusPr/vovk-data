package org.nazarius.VovkDataCore.engine.relation;

import java.util.Collection;
import java.util.List;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/** Reads the rows behind a relationship from a particular kind of storage */
@FunctionalInterface
public interface RelatedRows {
    /**
     * Rows in which a column, or a composite key, has one of the values. They contain at least the requested columns;
     * the row ID may be missing.
     */
    List<Row> find(TableMetadata<?> metadata, Collection<String> columns, ColumnMetadata column, Collection<?> values);
}
