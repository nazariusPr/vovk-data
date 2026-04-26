package org.nazarius.VovkDataFiles.xml;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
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

// TO DO : fix edge cases for serialization from xml to object
public class XmlEntityReader implements FileEntityReader<XmlFileDescriptor> {

    private EntityMapper entityMapper;
    private final XmlMapper xmlMapper;

    public XmlEntityReader(EntityMapper entityMapper) {
        this.entityMapper = entityMapper;
        this.xmlMapper = new XmlMapper();
    }

    public void setEntityMapper(EntityMapper entityMapper) {
        this.entityMapper = entityMapper;
    }

    @Override
    public <T> List<T> findAll(XmlFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processXml(descriptor, nodes -> {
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
    public <T> T findById(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return processXml(descriptor, nodes -> {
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
    public <T> Page<T> readPage(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Pageable pageable) {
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
    public <T> List<T> find(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processXml(descriptor, nodes -> {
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
    public <T> Row fetchRow(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return processXml(descriptor, nodes -> {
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
    public <T> DataStore fetchStore(XmlFileDescriptor descriptor, TableMetadata<T> metadata) {
        return processXml(descriptor, nodes -> {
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
            Object value = (valueNode != null) ? valueNode.asText() : null;

            values.put(columnName, value);

            if (column.isPrimaryKey()) {
                id = value;
            }
        }

        return new DataRow(id, values);
    }

    private List<JsonNode> extractRowNodes(JsonNode root, String rowElementName) {
        List<JsonNode> nodes = new ArrayList<>();

        JsonNode rowNode = root.get(rowElementName);

        if (rowNode == null) {
            return nodes;
        }

        if (rowNode.isArray()) {
            rowNode.forEach(nodes::add);
        } else {
            nodes.add(rowNode);
        }

        return nodes;
    }

    private <R> R processXml(XmlFileDescriptor descriptor, Function<List<JsonNode>, R> processor) {

        Path path = descriptor.getPath();
        String rowElement = descriptor.getRowElementName();

        try (Reader reader = descriptor.getReader()) {

            JsonNode root = xmlMapper.readTree(reader);
            List<JsonNode> nodes = extractRowNodes(root, rowElement);

            return processor.apply(nodes);

        } catch (IOException e) {
            throw new RuntimeException("Error reading XML file: " + path, e);
        }
    }
}
