package org.nazarius.VovkDataCore.dsl;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortDirection;

public class DataStoreQuery<T> extends AbstractQuery<T> {
    private final EntityManager manager;
    private final EntityMapper mapper;
    private final TableMetadata<T> metadata;

    public DataStoreQuery(EntityManager manager, EntityMapper mapper, TableMetadata<T> metadata, Class<T> clazz) {
        super(clazz);
        this.manager = manager;
        this.mapper = mapper;
        this.metadata = metadata;
    }

    @Override
    public List<T> list() {
        DataStore store = manager.fetchStore(clazz);
        List<Row> rows = store.rows();
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(getCondition());
        Stream<Row> stream = rows.stream().filter(predicate);

        if (!getSorts().isEmpty()) {
            stream = stream.sorted(buildRowComparator());
        }

        if (getOffset() != null) {
            stream = stream.skip(getOffset());
        }

        if (getLimit() != null) {
            stream = stream.limit(getLimit());
        }

        return stream.map(row -> mapper.mapToEntity(row, metadata)).toList();
    }

    @Override
    public T first() {
        return list().stream().findFirst().orElse(null);
    }

    @Override
    public long count() {
        DataStore store = manager.fetchStore(clazz);
        List<Row> rows = store.rows();
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(getCondition());

        return rows.stream().filter(predicate).count();
    }

    @Override
    public int delete() {
        DataStore store = manager.fetchStore(clazz);
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(getCondition());

        List<Object> ids =
                store.rows().stream().filter(predicate).map(Row::getId).toList();

        return manager.deleteByIds(ids, clazz);
    }

    @Override
    public Page<T> page(Pageable pageable) {
        // TO DO
        return null;
    }

    private Comparator<Row> buildRowComparator() {
        Comparator<Row> comparator = null;

        for (Sort sort : getSorts()) {
            Comparator<Row> c = Comparator.comparing(
                    row -> (Comparable) row.get(sort.getField()), Comparator.nullsLast(Comparator.naturalOrder()));

            if (sort.getDirection() == SortDirection.DESC) {
                c = c.reversed();
            }

            comparator = (comparator == null) ? c : comparator.thenComparing(c);
        }

        return comparator;
    }
}
