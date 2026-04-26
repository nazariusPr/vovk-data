package org.nazarius.VovkDataFiles.csv;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.engine.mapper.DataRow;
import org.nazarius.VovkDataCore.engine.mapper.ListDataStore;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.Page;
import org.nazarius.VovkDataCore.utils.Pageable;
import org.nazarius.VovkDataFiles.api.FileEntityReader;

public class CsvEntityReader implements FileEntityReader<CsvFileDescriptor> {
    private final EntityMapper mapper;

    public CsvEntityReader(EntityMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public <T> List<T> findAll(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processCsv(descriptor, metadata, records -> {
            List<T> elems = new ArrayList<>();

            for (CSVRecord record : records) {
                Row row = toRow(record, metadata, descriptor.hasHeader());

                T obj = mapper.mapToEntity(row, metadata);
                elems.add(obj);
            }
            return elems;
        });
    }

    @Override
    public <T> T findById(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return processCsv(descriptor, metadata, records -> {
            for (CSVRecord record : records) {
                Row row = toRow(record, metadata, descriptor.hasHeader());

                String pkColumn = primaryKey.getColumnName();
                Class<?> columnType = primaryKey.getField().getType();
                Object value = convertValue(row.get(pkColumn), columnType);

                if (Objects.equals(id, value)) {
                    return mapper.mapToEntity(row, metadata);
                }
            }

            return null;
        });
    }

    @Override
    public <T> Page<T> readPage(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Pageable pageable) {
        List<T> allElems = findAll(descriptor, metadata);

        int totalElems = allElems.size();
        int pageSize = pageable.getSize();
        int pageNumber = pageable.getPage();

        // calculate start/end indices
        int fromIndex = pageNumber * pageSize;
        if (fromIndex >= totalElems) {
            return new Page<>(List.of(), pageNumber, totalElems, (totalElems + pageSize - 1) / pageSize);
        }

        int toIndex = Math.min(fromIndex + pageSize, totalElems);
        List<T> pageElems = allElems.subList(fromIndex, toIndex);

        long totalPages = (long) Math.ceil((double) totalElems / pageSize);

        return new Page<>(pageElems, pageNumber, totalElems, totalPages);
    }

    @Override
    public <T> List<T> find(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processCsv(descriptor, metadata, records -> {
            List<T> elems = new ArrayList<>();

            for (CSVRecord record : records) {
                Row row = toRow(record, metadata, descriptor.hasHeader());
                T obj = mapper.mapToEntity(row, metadata);

                if (predicate.test(obj)) {
                    elems.add(obj);
                }
            }
            return elems;
        });
    }

    @Override
    public <T> Row fetchRow(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processCsv(descriptor, metadata, records -> {
            for (CSVRecord record : records) {
                Row row = toRow(record, metadata, descriptor.hasHeader());
                T obj = mapper.mapToEntity(row, metadata);

                if (predicate.test(obj)) {
                    return row;
                }
            }
            return null;
        });
    }

    @Override
    public <T> DataStore fetchStore(CsvFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processCsv(descriptor, metadata, records -> {
            List<Row> rows = new ArrayList<>();

            for (CSVRecord record : records) {
                Row row = toRow(record, metadata, descriptor.hasHeader());
                rows.add(row);
            }
            return new ListDataStore(rows);
        });
    }

    private <T> Row toRow(CSVRecord record, TableMetadata<T> tableMetadata, boolean hasHeader) {
        Object id = null;
        List<ColumnMetadata> columnsMetadata =
                new ArrayList<>(tableMetadata.getColumns().values());
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();

        if (hasHeader) {
            for (ColumnMetadata column : columnsMetadata) {
                String columnName = column.getColumnName();

                Object value = record.isMapped(columnName) ? record.get(columnName) : null;
                values.put(columnName, value);

                if (column.isPrimaryKey()) {
                    id = value;
                }
            }
        } else {
            if (record.size() < columnsMetadata.size()) {
                throw new IllegalStateException("CSV column count (" + record.size()
                        + ") is less than metadata column count (" + columnsMetadata.size() + ")");
            }

            for (int i = 0; i < columnsMetadata.size(); i++) {
                String columnName = columnsMetadata.get(i).getColumnName();
                Object value = record.get(i);
                values.put(columnName, value);

                if (columnsMetadata.get(i).isPrimaryKey()) {
                    id = value;
                }
            }
        }

        return new DataRow(id, values);
    }

    private CSVFormat getCSVFormat(List<String> entityColumns, boolean hasHeader, char delimiter) {
        CSVFormat.Builder builder = CSVFormat.DEFAULT.builder().setDelimiter(delimiter);

        if (hasHeader) {
            builder.setHeader(entityColumns.toArray(new String[0])).setSkipHeaderRecord(true);
        }

        return builder.build();
    }

    private <R> R processCsv(
            CsvFileDescriptor descriptor, TableMetadata<?> metadata, Function<Iterable<CSVRecord>, R> processor) {
        Path path = descriptor.getPath();
        boolean hasHeader = descriptor.hasHeader();
        char delimiter = descriptor.getDelimiter();

        try (Reader reader = descriptor.getReader()) {
            List<String> columns = metadata.getColumns().values().stream()
                    .map(ColumnMetadata::getColumnName)
                    .toList();

            CSVFormat csvFormat = getCSVFormat(columns, hasHeader, delimiter);
            try (CSVParser records = csvFormat.parse(reader)) {
                return processor.apply(records);
            }
        } catch (IOException e) {
            throw new RuntimeException("Error reading CSV file: " + path, e);
        }
    }
}
