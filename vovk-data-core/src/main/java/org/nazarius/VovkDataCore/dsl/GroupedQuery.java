package org.nazarius.VovkDataCore.dsl;

import java.util.Arrays;
import java.util.List;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;

/** A query whose entities are divided into groups, see {@link AbstractQuery#groupBy(Property[])} */
public final class GroupedQuery<T> {
    private final AbstractQuery<T> query;
    private final List<ColumnMetadata> columns;

    GroupedQuery(AbstractQuery<T> query, List<ColumnMetadata> columns) {
        if (columns.isEmpty()) {
            throw new IllegalArgumentException("At least one field to group by is required");
        }
        this.query = query;
        this.columns = columns;
    }

    /**
     * Calculates the aggregates for every group. Without any, the result has all different values of the grouped fields.
     *
     * @return the groups in no particular order
     */
    public List<Group> select(Aggregate<?>... aggregates) {
        return query.calculate(columns, Arrays.asList(aggregates));
    }
}
