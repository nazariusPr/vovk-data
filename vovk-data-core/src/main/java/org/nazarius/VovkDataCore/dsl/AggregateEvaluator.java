package org.nazarius.VovkDataCore.dsl;

import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.utils.GeneralUtils;

/** Aggregates for storages without a query language of their own, with the results that a database would give */
final class AggregateEvaluator {
    private AggregateEvaluator() {}

    /** One row for each group, with the values of the columns followed by those of the aggregates */
    static List<Row> evaluate(List<Row> rows, List<ColumnMetadata> columns, List<Aggregate<?>> aggregates) {
        Map<List<Object>, List<Row>> groups = new LinkedHashMap<>();
        if (columns.isEmpty()) {
            // Even if there are no rows
            groups.put(List.of(), rows);
        } else {
            for (Row row : rows) {
                List<Object> key = new ArrayList<>();
                columns.forEach(column -> key.add(GeneralUtils.toEqualityKey(row.get(column.getColumnName()))));
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
            }
        }

        List<Row> results = new ArrayList<>();
        for (List<Row> group : groups.values()) {
            LinkedHashMap<String, Object> values = new LinkedHashMap<>();
            columns.forEach(
                    column -> values.put("g" + values.size(), group.getFirst().get(column.getColumnName())));
            aggregates.forEach(aggregate -> values.put("a" + values.size(), evaluate(group, aggregate)));
            results.add(new DataRow(null, values));
        }
        return results;
    }

    private static Object evaluate(List<Row> rows, Aggregate<?> aggregate) {
        if (aggregate.getFunction() == Aggregate.Function.COUNT) {
            return (long) rows.size();
        }

        List<Object> values = rows.stream()
                .map(row -> row.get(aggregate.getField()))
                .filter(Objects::nonNull)
                .toList();
        if (values.isEmpty()) {
            return null;
        }
        return switch (aggregate.getFunction()) {
            case SUM -> sum(values);
            case AVG -> sum(values).divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL128);
            case MIN -> values.stream().min(ORDER).orElseThrow();
            case MAX -> values.stream().max(ORDER).orElseThrow();
            case COUNT -> throw new IllegalStateException("Handled above");
        };
    }

    private static BigDecimal sum(List<Object> values) {
        return values.stream().map(value -> new BigDecimal(value.toString())).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // A database stores an enum as its name
    @SuppressWarnings("unchecked")
    private static final Comparator<Object> ORDER =
            Comparator.comparing(value -> (Comparable<Object>) (value instanceof Enum<?> e ? e.name() : value));
}
