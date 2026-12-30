package org.nazarius.VovkDataFiles.csv;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.GeneralUtils.defaultIfPrimitive;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.io.IOException;
import java.io.PushbackReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.nazarius.VovkDataCore.api.DataStore;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.dsl.RowPaging;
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
        return processCsv(descriptor, metadata, content -> {
            List<T> elems = new ArrayList<>();

            for (CSVRecord record : content.records()) {
                Row row = toRow(record, metadata, content.positions());

                T obj = mapper.mapToEntity(row, metadata);
                elems.add(obj);
            }
            return elems;
        });
    }

    @Override
    public <T> T findById(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return processCsv(descriptor, metadata, content -> {
            for (CSVRecord record : content.records()) {
                Row row = toRow(record, metadata, content.positions());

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
        List<Row> rows = fetchStore(descriptor, metadata).rows();
        return RowPaging.page(rows, pageable, List.of(), metadata, mapper);
    }

    @Override
    public <T> List<T> find(CsvFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processCsv(descriptor, metadata, content -> {
            List<T> elems = new ArrayList<>();

            for (CSVRecord record : content.records()) {
                Row row = toRow(record, metadata, content.positions());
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
        return processCsv(descriptor, metadata, content -> {
            for (CSVRecord record : content.records()) {
                Row row = toRow(record, metadata, content.positions());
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
        return processCsv(descriptor, metadata, content -> {
            List<Row> rows = new ArrayList<>();

            for (CSVRecord record : content.records()) {
                Row row = toRow(record, metadata, content.positions());
                rows.add(row);
            }
            return new ListDataStore(rows);
        });
    }

    <T> T toEntity(CSVRecord record, TableMetadata<T> metadata, Map<String, Integer> positions) {
        return mapper.mapToEntity(toRow(record, metadata, positions), metadata);
    }

    private <T> Row toRow(CSVRecord record, TableMetadata<T> metadata, Map<String, Integer> positions) {
        Object id = null;
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();

        for (ColumnMetadata column : metadata.getColumns().values()) {
            String columnName = column.getColumnName();
            Class<?> type = column.getField().getType();
            Integer position = positions.get(columnName);

            if (position != null && position >= record.size()) {
                throw new IllegalStateException(
                        "CSV record " + record.getRecordNumber() + " has no value for column: " + columnName);
            }

            String raw = position == null ? null : record.get(position);
            Object value = defaultIfPrimitive(convertValue(raw, type), type);
            values.put(columnName, value);

            if (column.isPrimaryKey()) {
                id = value;
            }
        }

        return new DataRow(id, values);
    }

    CsvContent read(CsvFileDescriptor descriptor, TableMetadata<?> metadata) {
        CSVFormat format = CSVFormat.DEFAULT
                .builder()
                .setDelimiter(descriptor.getDelimiter())
                .build();

        try (Reader reader = skipByteOrderMark(descriptor.getReader());
                CSVParser parser = format.parse(reader)) {
            List<CSVRecord> records = new ArrayList<>(parser.getRecords());
            List<String> columns = metadata.getColumns().values().stream()
                    .map(ColumnMetadata::getColumnName)
                    .toList();

            if (descriptor.hasHeader() && !records.isEmpty()) {
                List<String> header = records.removeFirst().toList();
                return new CsvContent(header, matchHeader(header, columns, metadata, descriptor), records);
            }

            // Without a header to go by, columns are in the order of the entity's fields
            Map<String, Integer> positions = new HashMap<>();
            for (int i = 0; i < columns.size(); i++) {
                positions.put(columns.get(i), i);
            }

            if (descriptor.hasHeader()) {
                return new CsvContent(columns, positions, records);
            }

            for (CSVRecord record : records) {
                if (record.size() < columns.size()) {
                    throw new IllegalStateException("CSV column count (" + record.size()
                            + ") is less than metadata column count (" + columns.size() + ")");
                }
            }
            return new CsvContent(List.of(), positions, records);
        } catch (IOException e) {
            throw new RuntimeException("Error reading CSV file: " + descriptor.getPath(), e);
        }
    }

    private Map<String, Integer> matchHeader(
            List<String> header, List<String> columns, TableMetadata<?> metadata, CsvFileDescriptor descriptor) {
        Map<String, Integer> positions = new HashMap<>();
        List<String> missing = new ArrayList<>();

        for (String column : columns) {
            int position = 0;
            while (position < header.size() && !header.get(position).trim().equalsIgnoreCase(column)) {
                position++;
            }

            if (position < header.size()) {
                positions.put(column, position);
            } else {
                missing.add(column);
            }
        }

        // A column the file lacks is fine for a new field, but next to unknown columns it looks like a mismatch
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        boolean keyMissing = primaryKey != null && missing.contains(primaryKey.getColumnName());

        if (keyMissing || (!missing.isEmpty() && header.size() > positions.size())) {
            throw new IllegalStateException("CSV header " + header + " of " + descriptor.getPath() + " does not match "
                    + metadata.getClazz().getSimpleName() + ", missing columns: " + missing);
        }

        return positions;
    }

    private Reader skipByteOrderMark(Reader source) throws IOException {
        PushbackReader reader = new PushbackReader(source);
        int first = reader.read();
        if (first != -1 && first != 0xFEFF) {
            reader.unread(first);
        }
        return reader;
    }

    private <R> R processCsv(
            CsvFileDescriptor descriptor, TableMetadata<?> metadata, Function<CsvContent, R> processor) {
        return processor.apply(read(descriptor, metadata));
    }
}
