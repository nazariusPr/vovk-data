package org.nazarius.VovkDataCore.dsl;

import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityManager;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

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
            stream = stream.sorted(RowPaging.comparator(getSorts()));
        }

        if (getOffset() != null) {
            stream = stream.skip(getOffset());
        }

        if (getLimit() != null) {
            stream = stream.limit(getLimit());
        }

        return mapper.mapToEntities(stream.toList(), metadata);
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
    protected List<Row> aggregate(List<ColumnMetadata> columns, List<Aggregate<?>> aggregates) {
        List<Row> matching = manager.fetchStore(clazz).rows().stream()
                .filter(ConditionEvaluator.toPredicate(getCondition()))
                .toList();
        return AggregateEvaluator.evaluate(matching, columns, aggregates);
    }

    @Override
    protected <E> AbstractQuery<E> queryFor(Class<E> entity) {
        return manager.query(entity);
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
        Predicate<Row> predicate = ConditionEvaluator.toPredicate(getCondition());
        List<Row> matching =
                manager.fetchStore(clazz).rows().stream().filter(predicate).toList();

        return RowPaging.page(matching, pageable, getSorts(), metadata, mapper);
    }
}
