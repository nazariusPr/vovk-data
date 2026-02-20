package org.nazarius.VovkDataInMemory.engine.reader;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityReader;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;

public class DefaultInMemoryEntityReader implements InMemoryEntityReader {
    private EntityMapper mapper;

    public DefaultInMemoryEntityReader(EntityMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public <T> List<T> findAll(Storage storage, TableMetadata<T> metadata) {
        Table table = requireTable(storage, metadata);
        Collection<Row> rows = table.findAll();

        List<T> result = new ArrayList<>(rows.size());
        for (Row row : rows) {
            result.add(mapper.mapToEntity(row, metadata));
        }
        return result;
    }

    @Override
    public <T> T findById(Storage storage, TableMetadata<T> metadata, Object id) {
        Table table = requireTable(storage, metadata);

        Optional<Row> optionalRow = table.findById(id);

        return optionalRow.map(row -> mapper.mapToEntity(row, metadata)).orElse(null);
    }

    @Override
    public <T> Page<T> readPage(Storage storage, TableMetadata<T> metadata, Pageable pageable) {
        List<T> all = findAll(storage, metadata);

        int page = pageable.getPage();
        int size = pageable.getSize();

        if (page < 0 || size <= 0) {
            throw new IllegalArgumentException("Invalid pageable parameters");
        }

        long totalElems = all.size();
        long totalPages = (long) Math.ceil((double) totalElems / size);

        int offset = page * size;

        List<T> content;
        if (offset >= totalElems) {
            content = List.of();
        } else {
            int end = Math.min(offset + size, (int) totalElems);
            content = all.subList(offset, end);
        }

        return new Page<>(content, page, totalElems, totalPages);
    }

    @Override
    public <T> List<T> find(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate) {
        Table table = requireTable(storage, metadata);
        Collection<Row> rows = table.findAll();

        List<T> result = new ArrayList<>();
        for (Row row : rows) {
            T entity = mapper.mapToEntity(row, metadata);
            if (predicate.test(entity)) {
                result.add(entity);
            }
        }
        return result;
    }

    @Override
    public <T> Row fetchRow(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate) {
        Table table = requireTable(storage, metadata);

        return table.findFirst(row -> predicate.test(mapper.mapToEntity(row, metadata)))
                .orElse(null);
    }

    @Override
    public <T> DataStore fetchStore(Storage storage, TableMetadata<T> metadata) {
        Table table = requireTable(storage, metadata);
        return table.fetchStore();
    }

    public void setMapper(EntityMapper mapper) {
        this.mapper = mapper;
    }

    private <T> Table requireTable(Storage storage, TableMetadata<T> metadata) {

        String tableName = metadata.getTableName();

        if (!storage.hasTable(tableName)) {
            throw new IllegalStateException("Table not registered: " + tableName);
        }

        return storage.getTable(tableName);
    }
}
