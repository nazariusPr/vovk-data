package org.nazarius.VovkDataCore.dsl;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataCore.utils.SortDirection;
import org.nazarius.VovkDataCore.utils.SortField;

/** Sorting and pagination of rows, shared by everything that pages outside a database. */
public final class RowPaging {
    private RowPaging() {}

    /** Pages the rows. The query sorts, when there are any, take precedence over the ones in the pageable. */
    public static <T> Page<T> page(
            List<Row> rows, Pageable pageable, List<Sort> querySorts, TableMetadata<T> metadata, EntityMapper mapper) {
        if (pageable == null) {
            throw new IllegalArgumentException("Pageable must not be null");
        }
        if (pageable.getPage() < 0 || pageable.getSize() <= 0) {
            throw new IllegalArgumentException("Invalid pageable parameters");
        }

        List<Sort> sorts = querySorts.isEmpty() ? toSorts(pageable.getSort(), metadata) : querySorts;
        Stream<Row> stream = rows.stream();
        if (!sorts.isEmpty()) {
            stream = stream.sorted(comparator(sorts));
        }

        long size = pageable.getSize();
        long totalElems = rows.size();
        long totalPages = (totalElems + size - 1) / size;

        List<T> elems = stream.skip(pageable.getPage() * size)
                .limit(size)
                .map(row -> mapper.mapToEntity(row, metadata))
                .toList();

        return new Page<>(elems, pageable.getPage(), totalElems, totalPages);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Comparator<Row> comparator(List<Sort> sorts) {
        Comparator<Row> comparator = null;

        for (Sort sort : sorts) {
            Comparator<Row> c = Comparator.comparing(
                    row -> (Comparable) row.get(sort.getField()), Comparator.nullsLast(Comparator.naturalOrder()));

            if (sort.getDirection() == SortDirection.DESC) {
                c = c.reversed();
            }

            comparator = (comparator == null) ? c : comparator.thenComparing(c);
        }

        return comparator;
    }

    private static List<Sort> toSorts(List<SortField> sortFields, TableMetadata<?> metadata) {
        if (sortFields == null) {
            return List.of();
        }
        return sortFields.stream()
                .map(sortField -> {
                    if (metadata.getColumnMetadata(sortField.getField()) == null) {
                        throw new IllegalArgumentException("Unknown sort field: " + sortField.getField());
                    }
                    return new Sort(sortField.getField(), sortField.getDirection());
                })
                .toList();
    }
}
