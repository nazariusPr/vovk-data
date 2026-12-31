package org.nazarius.VovkDataCore.dsl;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.scanner.DefaultEntityScanner;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.GeneralUtils;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;

public abstract class AbstractQuery<T> {
    // Databases limit the length of an IN list, Oracle to 1000
    private static final int MAX_VALUES = 500;

    protected final Class<T> clazz;

    protected Condition rootCondition;
    protected final List<Sort> sorts = new ArrayList<>();
    protected Integer limit;
    protected Integer offset;

    protected AbstractQuery(Class<T> clazz) {
        this.clazz = clazz;
    }

    public AbstractQuery<T> where(Condition condition) {
        requireOwnFields(condition);
        this.rootCondition = condition;
        return this;
    }

    public AbstractQuery<T> and(Condition condition) {
        requireOwnFields(condition);
        if (rootCondition == null) {
            rootCondition = condition;
        } else {
            rootCondition = CompositeCondition.and(rootCondition, condition);
        }
        return this;
    }

    public AbstractQuery<T> or(Condition condition) {
        requireOwnFields(condition);
        if (rootCondition == null) {
            rootCondition = condition;
        } else {
            rootCondition = CompositeCondition.or(rootCondition, condition);
        }
        return this;
    }

    public AbstractQuery<T> sort(Sort sort) {
        requireOwnField(sort.getField(), sort.getEntity());
        this.sorts.add(sort);
        return this;
    }

    public AbstractQuery<T> limit(int limit) {
        this.limit = limit;
        return this;
    }

    public AbstractQuery<T> offset(int offset) {
        this.offset = offset;
        return this;
    }

    public abstract List<T> list();

    public abstract T first();

    public abstract Page<T> page(Pageable pageable);

    public abstract long count();

    public abstract int delete();

    /** Sum of a field, or zero if there are no values. Like {@link #count()}, it does not depend on limit and offset. */
    public <R extends Number> BigDecimal sum(Property<T, R> field) {
        return calculate(Aggregates.sum(field));
    }

    /** Sum of a column, or zero if there are no values. Like {@link #count()}, it does not depend on limit and offset. */
    public BigDecimal sum(String field) {
        return calculate(Aggregates.sum(field));
    }

    /** Average of the values that are not null, or null if there are none */
    public <R extends Number> Double avg(Property<T, R> field) {
        return calculate(Aggregates.avg(field));
    }

    /** Average of the values that are not null, or null if there are none */
    public Double avg(String field) {
        return calculate(Aggregates.avg(field));
    }

    /** The smallest value, or null if there are none */
    public <R extends Comparable<? super R>> R min(Property<T, R> field) {
        return calculate(Aggregates.min(field));
    }

    /** The smallest value, or null if there are none */
    public Object min(String field) {
        return calculate(Aggregates.min(field));
    }

    /** The greatest value, or null if there are none */
    public <R extends Comparable<? super R>> R max(Property<T, R> field) {
        return calculate(Aggregates.max(field));
    }

    /** The greatest value, or null if there are none */
    public Object max(String field) {
        return calculate(Aggregates.max(field));
    }

    /**
     * Divides the entities that match the condition into groups with the same values:
     *
     * <pre>{@code
     * List<Group> groups = query.groupBy(User::getCity).select(count(), avg(User::getAge));
     * }</pre>
     *
     * <p>Sorting, limit and offset of the query have no effect on the groups.
     */
    @SafeVarargs
    public final GroupedQuery<T> groupBy(Property<T, ?>... fields) {
        return groupBy(Arrays.stream(fields)
                .map(field -> PropertyColumn.of(field).getName())
                .toArray(String[]::new));
    }

    /** Like {@link #groupBy(Property[])}, with the names of columns */
    public final GroupedQuery<T> groupBy(String... fields) {
        return new GroupedQuery<>(
                this, Arrays.stream(fields).map(this::columnOf).toList());
    }

    /**
     * Calculates aggregates of the entities that match the condition.
     *
     * @param columns to group by; without any there is one group, even if no entity matches
     * @return one row for each group, with the values of the columns followed by those of the aggregates
     */
    protected abstract List<Row> aggregate(List<ColumnMetadata> columns, List<Aggregate<?>> aggregates);

    /** A query for other entities in the same data source */
    protected abstract <E> AbstractQuery<E> queryFor(Class<E> entity);

    private <R> R calculate(Aggregate<R> aggregate) {
        return calculate(List.of(), List.of(aggregate)).getFirst().get(aggregate);
    }

    List<Group> calculate(List<ColumnMetadata> columns, List<Aggregate<?>> aggregates) {
        aggregates.forEach(this::requireSupported);

        List<Map<String, Object>> keys = new ArrayList<>();
        List<Group> groups = new ArrayList<>();
        BiFunction<JoinColumnMetadata, Object, Object> relatedEntities = relatedEntities(keys);
        for (Row row : aggregate(columns, aggregates)) {
            Map<String, Object> values = new LinkedHashMap<>();
            for (ColumnMetadata column : columns) {
                Object value = GeneralUtils.convertValue(row.get(values.size()), column.getType());
                values.put(column.getColumnName().toLowerCase(Locale.ROOT), value);
            }
            Map<Aggregate<?>, Object> results = new LinkedHashMap<>();
            for (int i = 0; i < aggregates.size(); i++) {
                Aggregate<?> aggregate = aggregates.get(i);
                results.put(aggregate, toResult(row.get(columns.size() + i), aggregate));
            }
            keys.add(values);
            groups.add(new Group(values, results, relatedEntities));
        }
        return groups;
    }

    private Object toResult(Object value, Aggregate<?> aggregate) {
        return switch (aggregate.getFunction()) {
            case COUNT -> ((Number) value).longValue();
            case SUM -> value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
            case AVG -> value == null ? null : ((Number) value).doubleValue();
            case MIN, MAX -> GeneralUtils.convertValue(
                    value, columnOf(aggregate.getField()).getType());
        };
    }

    // Not every database can do more than this, and a different result for each of them would not help
    private void requireSupported(Aggregate<?> aggregate) {
        if (aggregate.getFunction() == Aggregate.Function.COUNT) {
            return;
        }
        requireOwnField(aggregate.getField(), aggregate.getEntity());
        Class<?> type = GeneralUtils.boxed(columnOf(aggregate.getField()).getType());
        boolean supported =
                switch (aggregate.getFunction()) {
                    case SUM, AVG -> Number.class.isAssignableFrom(type);
                    default -> Comparable.class.isAssignableFrom(type) && type != Boolean.class && type != UUID.class;
                };
        if (!supported) {
            throw new IllegalArgumentException("Cannot calculate " + aggregate + " of " + clazz.getSimpleName()
                    + " for a " + type.getSimpleName());
        }
    }

    /** Loads the related entities of all groups once the first one is needed */
    private BiFunction<JoinColumnMetadata, Object, Object> relatedEntities(List<Map<String, Object>> groups) {
        Map<String, Map<Object, Object>> loaded = new HashMap<>();
        return (join, key) -> {
            String column = join.getColumnName().toLowerCase(Locale.ROOT);
            synchronized (loaded) {
                return loaded.computeIfAbsent(column, name -> {
                            Set<Object> keys = new HashSet<>();
                            groups.forEach(group -> keys.add(group.get(name)));
                            keys.remove(null);
                            return loadRelated(join, List.copyOf(keys));
                        })
                        .get(key);
            }
        };
    }

    private Map<Object, Object> loadRelated(JoinColumnMetadata join, List<Object> keys) {
        TableMetadata<?> target = metadata().getRelations().stream()
                .filter(relation -> relation.getJoinColumn() != null
                        && relation.getJoinColumn().getColumnName().equals(join.getColumnName()))
                .findFirst()
                .map(RelationMetadata::getTarget)
                .orElseThrow();
        ColumnMetadata primaryKey = target.getPrimaryKey();

        Map<Object, Object> entities = new HashMap<>();
        for (int from = 0; from < keys.size(); from += MAX_VALUES) {
            List<Object> part = keys.subList(from, Math.min(from + MAX_VALUES, keys.size()));
            queryFor(target.getClazz())
                    .where(Conditions.in(primaryKey.getColumnName(), part))
                    .list()
                    .forEach(entity -> entities.put(primaryKey.getValue(entity), entity));
        }
        return entities;
    }

    private TableMetadata<T> metadata() {
        return DefaultEntityScanner.scanStatic(clazz);
    }

    private ColumnMetadata columnOf(String name) {
        ColumnMetadata column = metadata().getColumnMetadata(name);
        if (column == null) {
            throw new IllegalArgumentException("Unknown column of " + clazz.getSimpleName() + ": " + name);
        }
        return column;
    }

    private void requireOwnFields(Condition condition) {
        if (condition instanceof SimpleCondition simple) {
            requireOwnField(simple.getField(), simple.getEntity());
        } else if (condition instanceof CompositeCondition composite) {
            composite.getConditions().forEach(this::requireOwnFields);
        }
    }

    // City::getName must not be taken for the name of a user
    private void requireOwnField(String field, Class<?> entity) {
        if (entity != null && !entity.isAssignableFrom(clazz)) {
            throw new IllegalArgumentException("The column " + field + " was taken from " + entity.getSimpleName()
                    + ", but this is a query for " + clazz.getSimpleName());
        }
    }

    public Condition getCondition() {
        return rootCondition;
    }

    public List<Sort> getSorts() {
        return sorts;
    }

    public Integer getLimit() {
        return limit;
    }

    public Integer getOffset() {
        return offset;
    }

    public Class<T> getClazz() {
        return clazz;
    }
}
