package org.nazarius.VovkDataFiles.xml;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.xml.XmlMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.EntityValidator;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.utils.MetadataUtils;
import org.nazarius.VovkDataFiles.api.FileEntityPersister;

public class XmlEntityPersister implements FileEntityPersister<XmlFileDescriptor> {
    private final EntityValidator validator;
    private final XmlEntityReader reader;
    private final EntityMapper mapper;
    private final XmlMapper xmlMapper;

    public XmlEntityPersister(EntityValidator validator, XmlEntityReader reader, EntityMapper mapper) {
        this.validator = validator;
        this.reader = reader;
        this.mapper = mapper;
        this.xmlMapper = new XmlMapper();
    }

    @Override
    public <T> int deleteById(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Object id) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        if (id == null) {
            throw new IllegalStateException(String.format(
                    "Primary key value is null for entity %s",
                    metadata.getClazz().getSimpleName()));
        }

        return rewriteWithDelete(descriptor, metadata, entity -> {
            Object pkValue = primaryKey.getValue(entity);
            return pkValue != null && pkValue.equals(id);
        });
    }

    @Override
    public <T> int deleteByIds(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Collection<Object> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);

        return rewriteWithDelete(descriptor, metadata, entity -> {
            Object pkValue = primaryKey.getValue(entity);
            return pkValue != null && ids.contains(pkValue);
        });
    }

    @Override
    public <T> int delete(XmlFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        Object id = requirePrimaryKeyValue(metadata, entity);
        return deleteById(descriptor, metadata, id);
    }

    @Override
    public <T> int delete(XmlFileDescriptor descriptor, TableMetadata<T> metadata) {
        return delete(descriptor, metadata, (Predicate<T>) entity -> true);
    }

    @Override
    public <T> int delete(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteWithDelete(descriptor, metadata, predicate);
    }

    @Override
    public <T> int update(XmlFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        validator.validateOrThrow(entity, metadata);

        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        Object id = requirePrimaryKeyValue(metadata, entity);

        return rewriteWithReplace(
                descriptor,
                metadata,
                existing -> {
                    Object existingId = primaryKey.getValue(existing);
                    return existingId != null && existingId.equals(id);
                },
                entity);
    }

    @Override
    public <T> int insert(XmlFileDescriptor descriptor, TableMetadata<T> metadata, T entity) {
        List<T> entities = List.of(entity);
        return insert(descriptor, metadata, entities);
    }

    @Override
    public <T> int insert(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return 0;
        }

        long currentId = (Long) getCurrentId(descriptor, metadata);
        for (T entity : entities) {
            validator.validateOrThrow(entity, metadata);

            Object id;
            ColumnMetadata primaryKey = requirePrimaryKey(metadata);
            switch (primaryKey.getGenerationType()) {
                case MANUAL -> id = MetadataUtils.requirePrimaryKeyValue(metadata, entity);
                case AUTO -> {
                    currentId++;
                    id = convertValue(currentId, primaryKey.getField().getType());
                }
                case UUID -> id = UUID.randomUUID().toString();
                default -> throw new IllegalStateException(
                        "Unsupported GenerationType: " + primaryKey.getGenerationType());
            }

            if (primaryKey.getGenerationType() != GenerationType.MANUAL) {
                MetadataUtils.setPrimaryKeyValue(metadata, entity, id);
            }
        }

        return rewriteWithAppend(descriptor, metadata, entities);
    }

    private <T> int rewriteWithAppend(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Collection<T> entities) {
        return rewriteXmlAtomically(descriptor, metadata, Function.identity(), entities);
    }

    private <T> int rewriteWithReplace(
            XmlFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> matcher, T replacement) {
        return rewriteXmlAtomically(descriptor, metadata, entity -> matcher.test(entity) ? replacement : entity, null);
    }

    private <T> int rewriteWithDelete(XmlFileDescriptor descriptor, TableMetadata<T> metadata, Predicate<T> predicate) {
        return rewriteXmlAtomically(descriptor, metadata, entity -> predicate.test(entity) ? null : entity, null);
    }

    private <T> int rewriteXmlAtomically(
            XmlFileDescriptor descriptor,
            TableMetadata<T> metadata,
            Function<T, T> transformer,
            Collection<T> appendedEntities) {
        try {
            Path path = descriptor.getPath();
            List<T> entities = reader.findAll(descriptor, metadata);

            List<Row> newRows = new ArrayList<>();
            int affected = 0;

            for (T entity : entities) {
                T transformed = transformer.apply(entity);

                if (transformed == null) {
                    affected++; // deleted
                    continue;
                }

                if (!transformed.equals(entity)) {
                    affected++; // updated
                }

                newRows.add(mapper.mapToRow(transformed, metadata));
            }

            if (appendedEntities != null) {
                for (T entity : appendedEntities) {
                    newRows.add(mapper.mapToRow(entity, metadata));
                    affected++;
                }
            }

            Path tempFile = Files.createTempFile(path.getParent(), "temp-", ".xml");

            String rowElement = descriptor.getRowElementName();
            String arrayProperty = rowElement; // Use rowElementName as the array property

            // Create root object
            ObjectNode rootNode = xmlMapper.createObjectNode();
            ArrayNode arrayNode = xmlMapper.createArrayNode();

            for (Row row : newRows) {
                ObjectNode rowNode = xmlMapper.createObjectNode();
                for (ColumnMetadata column : metadata.getColumns().values()) {
                    Object val = row.get(column.getColumnName());
                    if (val != null) {
                        rowNode.put(column.getColumnName(), val.toString());
                    } else {
                        rowNode.putNull(column.getColumnName());
                    }
                }
                arrayNode.add(rowNode);
            }

            rootNode.set(arrayProperty, arrayNode);

            xmlMapper.writeValue(tempFile.toFile(), rootNode);

            Files.move(tempFile, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);

            return affected;

        } catch (IOException e) {
            throw new RuntimeException("Failed to rewrite XML file atomically: " + descriptor.getPath(), e);
        }
    }

    private <T> Object getCurrentId(XmlFileDescriptor descriptor, TableMetadata<T> metadata) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return reader.findAll(descriptor, metadata).stream()
                .filter(Objects::nonNull)
                .map(primaryKey::getValue)
                .mapToLong(value -> ((Number) value).longValue())
                .max()
                .orElse(0L);
    }
}
