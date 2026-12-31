package org.nazarius.VovkDataCore.dsl;

import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;

/** Entities with the same values in the grouped columns, see {@link GroupedQuery} */
public final class Group {
    // By lower-case column name
    private final Map<String, Object> values;
    private final Map<Aggregate<?>, Object> aggregates;
    private final BiFunction<JoinColumnMetadata, Object, Object> relatedEntities;

    Group(
            Map<String, Object> values,
            Map<Aggregate<?>, Object> aggregates,
            BiFunction<JoinColumnMetadata, Object, Object> relatedEntities) {
        this.values = values;
        this.aggregates = aggregates;
        this.relatedEntities = relatedEntities;
    }

    /**
     * The value that all entities of this group have in a grouped field. It can be null: entities without a value form a
     * group as well.
     *
     * <p>For a relationship this is the related entity. The first call loads those of all groups together; use {@link
     * #get(String)} if the foreign key is enough.
     */
    @SuppressWarnings("unchecked")
    public <T, R> R get(Property<T, R> field) {
        PropertyColumn column = PropertyColumn.of(field);
        Object value = get(column.getName());
        if (value != null && column.column() instanceof JoinColumnMetadata join) {
            value = relatedEntities.apply(join, value);
        }
        return (R) value;
    }

    /** The value of a grouped column */
    public Object get(String column) {
        String key = column.toLowerCase(Locale.ROOT);
        if (!values.containsKey(key)) {
            throw new IllegalArgumentException(
                    "The query is not grouped by " + column + ", only by " + values.keySet());
        }
        return values.get(key);
    }

    /** The result of an aggregate that was selected, for example {@code group.get(avg(User::getAge))} */
    @SuppressWarnings("unchecked")
    public <R> R get(Aggregate<R> aggregate) {
        if (!aggregates.containsKey(aggregate)) {
            throw new IllegalArgumentException(
                    "The query does not select " + aggregate + ", only " + aggregates.keySet());
        }
        return (R) aggregates.get(aggregate);
    }

    @Override
    public String toString() {
        return "Group" + values + aggregates;
    }
}
