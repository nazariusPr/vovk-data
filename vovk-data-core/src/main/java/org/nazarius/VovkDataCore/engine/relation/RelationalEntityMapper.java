package org.nazarius.VovkDataCore.engine.relation;

import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.nazarius.VovkDataCore.api.EntityMapper;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.RelationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * Adds related entities to what another mapper produces. Eager ones are read with one lookup per relationship for all
 * rows together, lazy ones are replaced by proxies.
 */
public class RelationalEntityMapper implements EntityMapper {
    private final EntityMapper fields;
    private final RelatedRows eagerRows;
    private final RelatedRows lazyRows;

    public RelationalEntityMapper(EntityMapper fields, RelatedRows rows) {
        this(fields, rows, rows);
    }

    private RelationalEntityMapper(EntityMapper fields, RelatedRows eagerRows, RelatedRows lazyRows) {
        this.fields = fields;
        this.eagerRows = eagerRows;
        this.lazyRows = lazyRows;
    }

    /** The same mapper with another source for eager entities, such as the connection of the current query */
    public RelationalEntityMapper readingFrom(RelatedRows rows) {
        return new RelationalEntityMapper(fields, rows, lazyRows);
    }

    @Override
    public <T> Row mapToRow(T entity, TableMetadata<T> metadata) {
        return fields.mapToRow(entity, metadata);
    }

    @Override
    public <T> T mapToEntity(Row row, TableMetadata<T> metadata) {
        return mapToEntities(List.of(row), metadata).getFirst();
    }

    @Override
    public <T> List<T> mapToEntities(List<Row> rows, TableMetadata<T> metadata) {
        List<T> entities = fields.mapToEntities(rows, metadata);
        if (metadata.getRelations().isEmpty() || rows.isEmpty()) {
            return entities;
        }

        Graph graph = new Graph();
        for (int i = 0; i < rows.size(); i++) {
            graph.remember(metadata, idOf(rows.get(i), metadata), entities.get(i));
        }
        graph.pending.put(metadata.getClazz(), new Batch(metadata, rows, new ArrayList<>(entities)));
        graph.resolve();
        return entities;
    }

    /** @param known entities that the loaded one may refer to, so that it does not get other copies of them */
    private Object loadLazily(RelationMetadata relation, Object id, Map<Key, Object> known) {
        TableMetadata<?> target = relation.getTarget();
        List<Row> rows = lazyRows.find(target, columnNames(target), requirePrimaryKey(target), List.of(id));
        if (rows.isEmpty()) {
            throw missing(relation, id);
        }

        Graph graph = readingFrom(lazyRows).new Graph();
        graph.entities.putAll(known);
        Object entity = graph.entityFor(rows.getFirst(), target);
        // Only a one-to-one relationship can be linked back, and there only one entity refers to the loaded one
        known.values().forEach(referring -> linkBack(relation, referring, entity));
        graph.resolve();
        return entity;
    }

    private Collection<Object> loadCollection(RelationMetadata relation, Key ownKey, Object entity) {
        TableMetadata<?> target = relation.getTarget();
        ColumnMetadata joinColumn = relation.getOppositeSide().getJoinColumn();

        Graph graph = readingFrom(lazyRows).new Graph();
        graph.entities.put(ownKey, entity);
        Collection<Object> collection = relation.newCollection();
        for (Row row : lazyRows.find(target, columnNames(target), joinColumn, List.of(ownKey.id()))) {
            Object related = graph.entityFor(row, target);
            linkBack(relation, entity, related);
            collection.add(related);
        }
        graph.resolve();
        return collection;
    }

    private static void linkBack(RelationMetadata relation, Object entity, Object related) {
        RelationMetadata opposite = relation.getOppositeSide();
        if (opposite != null && !opposite.isCollection() && opposite.getRelated(related) == null) {
            opposite.setRelated(related, entity);
        }
    }

    private static Object idOf(Row row, TableMetadata<?> metadata) {
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        return primaryKey == null ? null : primaryKey.read(row);
    }

    private static Key keyOf(Row row, TableMetadata<?> metadata) {
        return new Key(metadata.getClazz(), idOf(row, metadata));
    }

    private static List<String> columnNames(TableMetadata<?> metadata) {
        return metadata.getColumns().values().stream()
                .map(ColumnMetadata::getColumnName)
                .toList();
    }

    private static IllegalStateException missing(RelationMetadata relation, Object id) {
        return new IllegalStateException("Relationship " + relation + " refers to a missing "
                + relation.getTarget().getClazz().getSimpleName() + " with ID " + id);
    }

    private record Key(Class<?> type, Object id) {}

    private record Shared(Object proxy, Map<Key, Object> referring) {}

    private record Batch(TableMetadata<?> metadata, List<Row> rows, List<Object> entities) {}

    /** Entities read by one call. Each row becomes one object, which also ends circular references. */
    private final class Graph {
        private final Map<Key, Object> entities = new HashMap<>();
        // Collected per class, so that each relationship is read once per level. A queue instead of recursion, so that
        // long chains cannot exhaust the stack.
        private final Map<Class<?>, Batch> pending = new LinkedHashMap<>();
        // Rows that refer to the same entity share its proxy, so that it is loaded once for all of them
        private final Map<Key, Shared> shared = new HashMap<>();

        void remember(TableMetadata<?> metadata, Object id, Object entity) {
            if (id != null) {
                entities.putIfAbsent(new Key(metadata.getClazz(), id), entity);
            }
        }

        void resolve() {
            while (!pending.isEmpty()) {
                Batch batch = pending.remove(pending.keySet().iterator().next());
                for (RelationMetadata relation : batch.metadata().getRelations()) {
                    if (relation.isOwner()) {
                        resolveOwned(relation, batch);
                    } else if (relation.isCollection()) {
                        resolveCollection(relation, batch);
                    } else {
                        resolveMapped(relation, batch);
                    }
                }
            }
        }

        // The foreign key is in our own rows
        private void resolveOwned(RelationMetadata relation, Batch batch) {
            TableMetadata<?> target = relation.getTarget();
            ColumnMetadata joinColumn = relation.getJoinColumn();
            Map<Object, List<Object>> waiting = new LinkedHashMap<>();

            for (int i = 0; i < batch.rows().size(); i++) {
                Object entity = batch.entities().get(i);
                Row row = batch.rows().get(i);
                Object id = joinColumn.read(row);
                if (id == null || relation.getRelated(entity) != null) {
                    continue;
                }

                Object known = entities.get(new Key(target.getClazz(), id));
                if (known != null) {
                    link(relation, entity, known);
                } else if (relation.isLazy()) {
                    linkLazily(relation, entity, keyOf(row, batch.metadata()), id);
                } else {
                    waiting.computeIfAbsent(id, key -> new ArrayList<>()).add(entity);
                }
            }

            if (waiting.isEmpty()) {
                return;
            }

            ColumnMetadata primaryKey = requirePrimaryKey(target);
            for (Row row : eagerRows.find(target, columnNames(target), primaryKey, waiting.keySet())) {
                List<Object> referring = waiting.remove(idOf(row, target));
                if (referring != null) {
                    Object related = entityFor(row, target);
                    referring.forEach(entity -> link(relation, entity, related));
                }
            }
            if (!waiting.isEmpty()) {
                throw missing(relation, waiting.keySet().iterator().next());
            }
        }

        // The foreign key is in the rows of the related entity
        private void resolveMapped(RelationMetadata relation, Batch batch) {
            TableMetadata<?> target = relation.getTarget();
            ColumnMetadata joinColumn = relation.getOppositeSide().getJoinColumn();
            Map<Object, List<Object>> waiting = new LinkedHashMap<>();

            for (int i = 0; i < batch.rows().size(); i++) {
                Object entity = batch.entities().get(i);
                Object id = idOf(batch.rows().get(i), batch.metadata());
                if (id != null && relation.getRelated(entity) == null) {
                    waiting.computeIfAbsent(id, key -> new ArrayList<>()).add(entity);
                }
            }
            if (waiting.isEmpty()) {
                return;
            }

            // Whether there is a related entity at all is not in our own row. Even a lazy relationship has to look its
            // key up, or it could not be null.
            Collection<String> columns = columnNames(target);
            if (relation.isLazy()) {
                columns = new LinkedHashSet<>(requirePrimaryKey(target).getColumnNames());
                columns.add(joinColumn.getColumnName());
            }

            for (Row row : eagerRows.find(target, columns, joinColumn, waiting.keySet())) {
                Object id = joinColumn.read(row);
                List<Object> referred = waiting.get(id);
                if (referred == null) {
                    continue;
                }
                if (relation.getRelated(referred.getFirst()) != null) {
                    throw new IllegalStateException("Relationship " + relation + " is one-to-one, but more than one "
                            + target.getClazz().getSimpleName() + " refers to ID " + id);
                }

                Object relatedId = idOf(row, target);
                if (relation.isLazy() && !entities.containsKey(new Key(target.getClazz(), relatedId))) {
                    Key ownKey = new Key(batch.metadata().getClazz(), id);
                    referred.forEach(entity -> linkLazily(relation, entity, ownKey, relatedId));
                } else {
                    Object related = entityFor(row, target);
                    referred.forEach(entity -> link(relation, entity, related));
                }
            }
        }

        // Like above, but any number of rows can refer to an entity, and none means an empty collection
        private void resolveCollection(RelationMetadata relation, Batch batch) {
            TableMetadata<?> target = relation.getTarget();
            ColumnMetadata joinColumn = relation.getOppositeSide().getJoinColumn();
            Map<Object, List<Object>> waiting = new LinkedHashMap<>();

            for (int i = 0; i < batch.rows().size(); i++) {
                Object entity = batch.entities().get(i);
                Key ownKey = keyOf(batch.rows().get(i), batch.metadata());
                if (ownKey.id() == null) {
                    continue;
                }

                if (relation.isLazy()) {
                    relation.setRelated(
                            entity,
                            LazyCollection.create(
                                    relation.getField().getType(), () -> loadCollection(relation, ownKey, entity)));
                } else {
                    relation.setRelated(entity, relation.newCollection());
                    waiting.computeIfAbsent(ownKey.id(), key -> new ArrayList<>())
                            .add(entity);
                }
            }
            if (waiting.isEmpty()) {
                return;
            }

            for (Row row : eagerRows.find(target, columnNames(target), joinColumn, waiting.keySet())) {
                Object id = joinColumn.read(row);
                Object related = entityFor(row, target);
                for (Object entity : waiting.getOrDefault(id, List.of())) {
                    collectionOf(relation, entity).add(related);
                    linkBack(relation, entity, related);
                }
            }
        }

        @SuppressWarnings("unchecked")
        private Collection<Object> collectionOf(RelationMetadata relation, Object entity) {
            return (Collection<Object>) relation.getRelated(entity);
        }

        private Object entityFor(Row row, TableMetadata<?> metadata) {
            Key key = keyOf(row, metadata);
            Object known = entities.get(key);
            if (known != null) {
                return known;
            }

            Object entity = fields.mapToEntity(row, metadata);
            entities.put(key, entity);
            Batch batch = pending.computeIfAbsent(
                    metadata.getClazz(), type -> new Batch(metadata, new ArrayList<>(), new ArrayList<>()));
            batch.rows().add(row);
            batch.entities().add(entity);
            return entity;
        }

        private void link(RelationMetadata relation, Object entity, Object related) {
            relation.setRelated(entity, related);
            linkBack(relation, entity, related);
        }

        private void linkLazily(RelationMetadata relation, Object entity, Key ownKey, Object id) {
            TableMetadata<?> target = relation.getTarget();
            if (relation.getType() != RelationType.MANY_TO_ONE) {
                Map<Key, Object> known = Map.of(ownKey, entity);
                relation.setRelated(entity, LazyEntities.create(target, id, () -> loadLazily(relation, id, known)));
                return;
            }

            Shared proxy = shared.computeIfAbsent(new Key(target.getClazz(), id), key -> {
                Map<Key, Object> referring = new HashMap<>();
                return new Shared(
                        LazyEntities.create(target, id, () -> loadLazily(relation, id, referring)), referring);
            });
            proxy.referring().putIfAbsent(ownKey, entity);
            relation.setRelated(entity, proxy.proxy());
        }
    }
}
