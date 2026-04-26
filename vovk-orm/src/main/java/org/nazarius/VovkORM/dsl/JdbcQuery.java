package org.nazarius.VovkORM.dsl;

import java.util.List;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.AbstractQuery;
import org.nazarius.VovkDataCore.dsl.Sort;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortField;
import org.nazarius.VovkORM.api.SqlEntityManager;
import org.nazarius.VovkORM.sql.builder.Select;
import org.nazarius.VovkORM.sql.common.Column;
import org.nazarius.VovkORM.sql.common.Where;

public class JdbcQuery<T> extends AbstractQuery<T> {
    private final SqlEntityManager entityManager;
    private final TableMetadata<T> metadata;

    public JdbcQuery(SqlEntityManager entityManager, TableMetadata<T> metadata, Class<T> clazz) {
        super(clazz);
        this.entityManager = entityManager;
        this.metadata = metadata;
    }

    @Override
    public List<T> list() {
        return entityManager.find(toListSelect(), clazz);
    }

    @Override
    public T first() {
        Integer previous = limit;
        try {
            limit = 1;
            List<T> list = list();
            return list.isEmpty() ? null : list.getFirst();
        } finally {
            limit = previous;
        }
    }

    @Override
    public long count() {
        String table = metadata.getTableName();
        Column countCol = Column.name("*").count().alias("c");
        Select select = Select.select(countCol).from(table);

        Where whereClause = DslTranslator.toWhere(getCondition(), metadata);
        if (whereClause != null) {
            select = select.where(whereClause);
        }

        Row row = entityManager.fetchRow(select);
        if (row == null) {
            return 0L;
        }

        Object value = row.get("c");
        if (value == null) {
            value = row.get(0);
        }
        if (value instanceof Number num) {
            return num.longValue();
        }

        return Long.parseLong(String.valueOf(value));
    }

    @Override
    public int delete() {
        Where whereClause = DslTranslator.toWhere(getCondition(), metadata);
        if (whereClause == null) {
            return entityManager.deleteAll(clazz);
        }

        return entityManager.delete(whereClause, clazz);
    }

    @Override
    public Page<T> page(Pageable pageable) {
        if (pageable == null) {
            throw new IllegalArgumentException("Pageable must not be null");
        }

        List<SortField> sortFields = toPageSortFields(pageable);
        Pageable merged = new Pageable(pageable.getPage(), pageable.getSize(), sortFields);
        Where whereClause = DslTranslator.toWhere(getCondition(), metadata);

        return entityManager.find(whereClause, merged, clazz);
    }

    private List<SortField> toPageSortFields(Pageable pageable) {
        if (!getSorts().isEmpty()) {
            return getSorts().stream().map(this::toSortField).toList();
        }
        return pageable.getSort();
    }

    private SortField toSortField(Sort sort) {
        String col = DslTranslator.resolveColumn(sort.getField(), metadata);
        return new SortField(col, sort.getDirection());
    }

    private Select toListSelect() {
        String[] columns = metadata.getColumns().values().stream()
                .map(ColumnMetadata::getColumnName)
                .toArray(String[]::new);

        Select select = Select.select(columns).from(metadata.getTableName());
        Where whereClause = DslTranslator.toWhere(getCondition(), metadata);
        if (whereClause != null) {
            select = select.where(whereClause);
        }

        for (Sort sort : getSorts()) {
            String col = DslTranslator.resolveColumn(sort.getField(), metadata);
            select = select.orderBy(col + " " + sort.getDirection());
        }

        if (getOffset() != null) {
            select = select.offset(getOffset().longValue());
        }
        if (getLimit() != null) {
            select = select.limit(getLimit().longValue());
        }

        return select;
    }
}
