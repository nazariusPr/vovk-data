package org.nazarius.VovkDataInMemory.engine.reader;

import static org.nazarius.VovkDataInMemory.utils.InMemoryUtils.requireTable;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.RowPaging;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataInMemory.api.InMemoryEntityReader;
import org.nazarius.VovkDataInMemory.api.Storage;
import org.nazarius.VovkDataInMemory.api.Table;

public class DefaultInMemoryEntityReader implements InMemoryEntityReader {
    private final EntityMapper mapper;

    public DefaultInMemoryEntityReader(EntityMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public <T> List<T> findAll(Storage storage, TableMetadata<T> metadata) {
        return mapper.mapToEntities(fetchStore(storage, metadata).rows(), metadata);
    }

    @Override
    public <T> T findById(Storage storage, TableMetadata<T> metadata, Object id) {
        Table table = requireTable(storage, metadata);
        Optional<Row> optionalRow = table.findById(id);

        return optionalRow.map(row -> mapper.mapToEntity(row, metadata)).orElse(null);
    }

    @Override
    public <T> Page<T> readPage(Storage storage, TableMetadata<T> metadata, Pageable pageable) {
        List<Row> rows = fetchStore(storage, metadata).rows();
        return RowPaging.page(rows, pageable, List.of(), metadata, mapper);
    }

    @Override
    public <T> List<T> find(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate) {
        List<T> entities = findAll(storage, metadata);
        entities.removeIf(predicate.negate());
        return entities;
    }

    @Override
    public <T> Row fetchRow(Storage storage, TableMetadata<T> metadata, Predicate<T> predicate) {
        List<Row> rows = fetchStore(storage, metadata).rows();
        List<T> entities = mapper.mapToEntities(rows, metadata);

        for (int i = 0; i < rows.size(); i++) {
            if (predicate.test(entities.get(i))) {
                return rows.get(i);
            }
        }
        return null;
    }

    @Override
    public <T> DataStore fetchStore(Storage storage, TableMetadata<T> metadata) {
        Table table = requireTable(storage, metadata);
        return table.fetchStore();
    }
}
