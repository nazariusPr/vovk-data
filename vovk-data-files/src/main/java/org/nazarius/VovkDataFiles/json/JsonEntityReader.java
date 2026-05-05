package org.nazarius.VovkDataFiles.json;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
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

public class JsonEntityReader implements FileEntityReader<JsonFileDescriptor> {

    private EntityMapper entityMapper;
    private final ObjectMapper objectMapper;

    public JsonEntityReader(EntityMapper entityMapper) {
        this.entityMapper = entityMapper;
        this.objectMapper = new ObjectMapper();
    }

    public void setEntityMapper(EntityMapper entityMapper) {
        this.entityMapper = entityMapper;
    }

    @Override
    public <T> List<T> findAll(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processJson(descriptor, nodes -> {
            List<T> elems = new ArrayList<>();

            for (JsonNode node : nodes) {
                Row row = toRow(node, metadata);
                T obj = entityMapper.mapToEntity(row, metadata);
                elems.add(obj);
            }

            return elems;
        });
    }

    @Override
    public <T> T findById(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return processJson(descriptor, nodes -> {
            for (JsonNode node : nodes) {
                Row row = toRow(node, metadata);

                String pkColumn = primaryKey.getColumnName();
                Class<?> columnType = primaryKey.getField().getType();
                Object value = convertValue(row.get(pkColumn), columnType);

                if (Objects.equals(id, value)) {
                    return entityMapper.mapToEntity(row, metadata);
                }
            }

            return null;
        });
    }

    @Override
    public <T> Page<T> readPage(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Pageable pageable) {
        List<T> allElems = findAll(descriptor, metadata);

        int totalElems = allElems.size();
        int pageSize = pageable.getSize();
        int pageNumber = pageable.getPage();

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
    public <T> List<T> find(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processJson(descriptor, nodes -> {
            List<T> elems = new ArrayList<>();

            for (JsonNode node : nodes) {
                Row row = toRow(node, metadata);
                T obj = entityMapper.mapToEntity(row, metadata);

                if (predicate.test(obj)) {
                    elems.add(obj);
                }
            }

            return elems;
        });
    }

    @Override
    public <T> Row fetchRow(JsonFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processJson(descriptor, nodes -> {
            for (JsonNode node : nodes) {
                Row row = toRow(node, metadata);
                T obj = entityMapper.mapToEntity(row, metadata);

                if (predicate.test(obj)) {
                    return row;
                }
            }

            return null;
        });
    }

    @Override
    public <T> DataStore fetchStore(JsonFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processJson(descriptor, nodes -> {
            List<Row> rows = new ArrayList<>();

            for (JsonNode node : nodes) {
                Row row = toRow(node, metadata);
                rows.add(row);
            }

            return new ListDataStore(rows);
        });
    }

    private <T> Row toRow(JsonNode node, TableMetadata<T> metadata) {
        Object id = null;
        LinkedHashMap<String, Object> values = new LinkedHashMap<>();

        for (ColumnMetadata column : metadata.getColumns().values()) {
            String columnName = column.getColumnName();

            JsonNode valueNode = node.get(columnName);
            Object value = (valueNode != null && !valueNode.isNull()) ? valueNode.asText() : null;

            values.put(columnName, value);

            if (column.isPrimaryKey()) {
                id = value;
            }
        }

        return new DataRow(id, values);
    }

    private List<JsonNode> extractRowNodes(JsonNode root, String arrayPropertyName) {
        List<JsonNode> nodes = new ArrayList<>();

        JsonNode arrayNode;
        if (arrayPropertyName != null) {
            arrayNode = root.get(arrayPropertyName);
        } else {
            arrayNode = root;
        }

        if (arrayNode == null || !arrayNode.isArray()) {
            return nodes;
        }

        arrayNode.forEach(nodes::add);

        return nodes;
    }

    private <R> R processJson(JsonFileDescriptor descriptor, Function<List<JsonNode>, R> processor) {
        Path path = descriptor.getPath();
        String arrayProperty = descriptor.getArrayPropertyName();

        try (Reader reader = descriptor.getReader()) {
            JsonNode root = objectMapper.readTree(reader);
            List<JsonNode> nodes = extractRowNodes(root, arrayProperty);

            return processor.apply(nodes);

        } catch (IOException e) {
            throw new RuntimeException("Error reading JSON file: " + path, e);
        }
    }
}
