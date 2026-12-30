package org.nazarius.VovkDataCore.engine.relation;

import static org.nazarius.VovkDataCore.utils.GeneralUtils.convertValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.hasPrimaryKeyValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKey;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.requirePrimaryKeyValue;
import static org.nazarius.VovkDataCore.utils.MetadataUtils.setPrimaryKeyValue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import org.nazarius.VovkDataCore.api.Row;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.KeyPartMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;

/**
 * Passes one save, update or delete on to related entities, in the order that foreign keys require: an entity is stored
 * after the ones it refers to and deleted before them. The returned counts do not include related entities.
 */
public final class CascadeExecutor {
    private final RelationOperations operations;
    // Entities usually refer to each other, so each one is handled only once
    private final Set<Object> visited = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<DeletedKey> deleted = new HashSet<>();
    private final Set<Class<?>> relatedClasses = new HashSet<>();
    private final Deque<Runnable> keyRestorers = new ArrayDeque<>();

    private record DeletedKey(Class<?> type, Object id) {}

    public CascadeExecutor(RelationOperations operations) {
        this.operations = operations;
    }

    /** Runs an action without a transaction, reporting the classes of related entities that may have changed */
    public static int run(
            RelationOperations operations, Consumer<Class<?>> onChange, ToIntFunction<CascadeExecutor> action) {
        CascadeExecutor cascade = new CascadeExecutor(operations);
        try {
            return action.applyAsInt(cascade);
        } finally {
            cascade.getRelatedClasses().forEach(onChange);
        }
    }

    /** Classes of the related entities that may have been changed */
    public Set<Class<?>> getRelatedClasses() {
        return relatedClasses;
    }

    /** Takes back assigned keys after a rollback, so that the entities count as unsaved again */
    public void restoreKeys() {
        while (!keyRestorers.isEmpty()) {
            keyRestorers.pop().run();
        }
    }

    public <T> int save(TableMetadata<T> metadata, Collection<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return operations.insert(metadata, entities);
        }

        entities.forEach(entity -> visited.add(LazyEntities.unwrap(entity)));
        cascadeWrite(metadata, entities, true, false);
        entities.forEach(entity -> rememberKey(metadata, entity));
        entities.forEach(entity -> takeKeyFromRelated(metadata, entity));
        int saved = 0;
        for (List<T> layer : inOrder(metadata, entities)) {
            saved += operations.insert(metadata, layer);
        }
        cascadeWrite(metadata, entities, false, false);
        return saved;
    }

    public <T> int update(TableMetadata<T> metadata, T entity) {
        requireSameKeyAsRelated(metadata, entity);
        // Otherwise related entities would be written on behalf of an entity that does not exist
        if (writesRelated(metadata, entity)
                && findExisting(metadata, List.of(requirePrimaryKeyValue(metadata, entity)))
                        .isEmpty()) {
            return 0;
        }

        visited.add(LazyEntities.unwrap(entity));
        cascadeWrite(metadata, List.of(entity), true, true);
        int updated = operations.update(metadata, entity);
        cascadeWrite(metadata, List.of(entity), false, true);
        return updated;
    }

    public <T> int delete(TableMetadata<T> metadata, Collection<?> ids) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        List<Object> remaining = new ArrayList<>();
        for (Object id : ids) {
            Object key = convertValue(id, primaryKey.getType());
            if (key != null && deleted.add(new DeletedKey(metadata.getClazz(), key))) {
                remaining.add(key);
            }
        }
        if (remaining.isEmpty()) {
            return 0;
        }

        Map<RelationMetadata, Set<Object>> referred = new LinkedHashMap<>();
        for (RelationMetadata relation : metadata.getRelations()) {
            if (!relation.cascades(CascadeType.REMOVE)) {
                continue;
            }
            relatedClasses.add(relation.getTarget().getClazz());

            if (relation.isOwner()) {
                String column = relation.getJoinColumn().getColumnName();
                referred.put(
                        relation,
                        valuesOf(
                                operations.find(metadata, List.of(column), primaryKey, remaining),
                                relation.getJoinColumn()));
            } else {
                ColumnMetadata targetKey = requirePrimaryKey(relation.getTarget());
                ColumnMetadata column = relation.getOppositeSide().getJoinColumn();
                List<Row> rows = operations.find(relation.getTarget(), targetKey.getColumnNames(), column, remaining);
                delete(relation.getTarget(), valuesOf(rows, targetKey));
            }
        }

        int count = 0;
        for (List<Object> layer : inOrder(metadata, primaryKey, remaining).reversed()) {
            count += operations.deleteByIds(metadata, layer);
        }
        referred.forEach((relation, keys) -> delete(relation.getTarget(), keys));
        return count;
    }

    @SuppressWarnings("unchecked")
    private void cascadeWrite(TableMetadata<?> metadata, Collection<?> entities, boolean owned, boolean updating) {
        for (RelationMetadata relation : metadata.getRelations()) {
            boolean merge = updating && relation.cascades(CascadeType.MERGE);
            boolean persist = merge || relation.cascades(CascadeType.PERSIST);
            if (relation.isOwner() != owned || !persist) {
                continue;
            }

            List<Object> related = new ArrayList<>();
            for (Object entity : entities) {
                for (Object value : loadedRelated(relation, entity)) {
                    if (visited.add(value)) {
                        related.add(value);
                    }
                }
            }
            if (related.isEmpty()) {
                continue;
            }

            TableMetadata<Object> target = (TableMetadata<Object>) relation.getTarget();
            relatedClasses.add(target.getClazz());

            List<Object> unsaved = findUnsaved(target, related);
            if (!unsaved.isEmpty()) {
                save(target, unsaved);
            }
            if (merge) {
                Set<Object> justSaved = Collections.newSetFromMap(new IdentityHashMap<>());
                justSaved.addAll(unsaved);
                for (Object entity : related) {
                    if (!justSaved.contains(entity) && update(target, entity) == 0) {
                        throw new IllegalStateException("Relationship " + relation + " refers to a missing "
                                + target.getClazz().getSimpleName() + " with ID "
                                + requirePrimaryKeyValue(target, entity));
                    }
                }
            }
        }
    }

    private boolean writesRelated(TableMetadata<?> metadata, Object entity) {
        return metadata.getRelations().stream()
                .filter(relation -> relation.cascades(CascadeType.PERSIST) || relation.cascades(CascadeType.MERGE))
                .anyMatch(relation -> !loadedRelated(relation, entity).isEmpty());
    }

    // What was never loaded has not been changed either
    private static List<Object> loadedRelated(RelationMetadata relation, Object entity) {
        Object value = relation.getRelated(entity);
        if (value == null || !LazyEntities.isLoaded(value)) {
            return List.of();
        }

        Collection<?> related = relation.isCollection() ? (Collection<?>) value : List.of(value);
        List<Object> loaded = new ArrayList<>();
        for (Object candidate : related) {
            if (candidate != null && LazyEntities.isLoaded(candidate)) {
                loaded.add(LazyEntities.unwrap(candidate));
            }
        }
        return loaded;
    }

    // Entities of one class can refer to each other, like the categories of a tree
    private static List<RelationMetadata> selfReferences(TableMetadata<?> metadata) {
        return metadata.getRelations().stream()
                .filter(relation -> relation.isOwner() && relation.getTarget().getClazz() == metadata.getClazz())
                .toList();
    }

    private static <T> List<List<T>> inOrder(TableMetadata<T> metadata, Collection<T> entities) {
        List<RelationMetadata> relations = selfReferences(metadata);
        if (relations.isEmpty() || entities.size() == 1) {
            return List.of(new ArrayList<>(entities));
        }

        Map<T, Collection<?>> references = new IdentityHashMap<>();
        for (T entity : entities) {
            List<Object> related = new ArrayList<>();
            relations.forEach(relation -> related.addAll(loadedRelated(relation, entity)));
            references.put(LazyEntities.unwrap(entity), related);
        }
        return inOrder(
                entities.stream().map(LazyEntities::unwrap).toList(),
                references,
                () -> Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private List<List<Object>> inOrder(TableMetadata<?> metadata, ColumnMetadata primaryKey, List<Object> ids) {
        List<RelationMetadata> relations = selfReferences(metadata);
        if (relations.isEmpty() || ids.size() == 1) {
            return List.of(ids);
        }

        Set<String> columns = new LinkedHashSet<>();
        columns.addAll(primaryKey.getColumnNames());
        relations.forEach(relation -> columns.add(relation.getJoinColumn().getColumnName()));

        Map<Object, Collection<?>> references = new HashMap<>();
        for (Row row : operations.find(metadata, columns, primaryKey, ids)) {
            Set<Object> referred = new HashSet<>();
            relations.forEach(relation -> referred.addAll(valuesOf(List.of(row), relation.getJoinColumn())));
            Object id = primaryKey.read(row);
            referred.remove(id);
            references.put(id, referred);
        }
        return inOrder(ids, references, HashSet::new);
    }

    /** Splits items into layers, each of which refers only to earlier ones. Circular references stay together. */
    private static <T> List<List<T>> inOrder(
            List<T> items, Map<T, Collection<?>> references, Supplier<Set<Object>> newSet) {
        List<List<T>> layers = new ArrayList<>();
        List<T> remaining = items;

        while (!remaining.isEmpty()) {
            Set<Object> waiting = newSet.get();
            waiting.addAll(remaining);

            List<T> layer = new ArrayList<>();
            List<T> later = new ArrayList<>();
            for (T item : remaining) {
                boolean ready = references.getOrDefault(item, List.of()).stream()
                        .noneMatch(referred -> referred != item && waiting.contains(referred));
                (ready ? layer : later).add(item);
            }

            if (layer.isEmpty()) {
                layers.add(later);
                break;
            }
            layers.add(layer);
            remaining = later;
        }
        return layers;
    }

    private List<Object> findUnsaved(TableMetadata<Object> metadata, List<Object> entities) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        List<Object> unsaved = new ArrayList<>();
        List<Object> unclear = new ArrayList<>();

        for (Object entity : entities) {
            if (!hasPrimaryKeyValue(primaryKey, entity)) {
                unsaved.add(entity);
            } else if (primaryKey.getGenerationType() != GenerationType.AUTO) {
                // The application may set such keys itself, before the entity is saved
                unclear.add(entity);
            }
        }

        if (!unclear.isEmpty()) {
            Set<Object> existing = findExisting(
                    metadata, unclear.stream().map(primaryKey::getValue).toList());
            unclear.stream()
                    .filter(entity -> !existing.contains(primaryKey.getValue(entity)))
                    .forEach(unsaved::add);
        }
        return unsaved;
    }

    private Set<Object> findExisting(TableMetadata<?> metadata, List<Object> ids) {
        ColumnMetadata primaryKey = requirePrimaryKey(metadata);
        return valuesOf(operations.find(metadata, primaryKey.getColumnNames(), primaryKey, ids), primaryKey);
    }

    private static Set<Object> valuesOf(List<Row> rows, ColumnMetadata column) {
        return rows.stream().map(column::read).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    private static <T> void takeKeyFromRelated(TableMetadata<T> metadata, T entity) {
        for (RelationMetadata relation : metadata.getRelations()) {
            KeyPartMetadata part = relation.isOwner() ? relation.getJoinColumn().getKeyPart() : null;
            if (part != null && relation.getRelated(entity) != null) {
                CompositeKeyMetadata key = part.getKey();
                Object related = relation.getJoinColumn().getValue(entity);
                setPrimaryKeyValue(metadata, entity, key.with(key.getValue(entity), part, related));
            }
        }
    }

    private static void requireSameKeyAsRelated(TableMetadata<?> metadata, Object entity) {
        for (RelationMetadata relation : metadata.getRelations()) {
            KeyPartMetadata part = relation.isOwner() ? relation.getJoinColumn().getKeyPart() : null;
            if (part != null && relation.getRelated(entity) != null) {
                Object related = convertValue(relation.getJoinColumn().getValue(entity), part.getType());
                if (!Objects.equals(related, part.getValue(entity))) {
                    throw new IllegalStateException("Relationship " + relation + " is part of the primary key and"
                            + " cannot be changed by an update. Delete the entity and save a new one");
                }
            }
        }
    }

    private <T> void rememberKey(TableMetadata<T> metadata, T entity) {
        ColumnMetadata primaryKey = metadata.getPrimaryKey();
        if (primaryKey != null) {
            Object previous = primaryKey.getValue(entity);
            keyRestorers.push(() -> setPrimaryKeyValue(metadata, entity, previous));
        }
    }
}
