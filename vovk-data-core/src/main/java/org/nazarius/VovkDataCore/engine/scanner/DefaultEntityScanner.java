package org.nazarius.VovkDataCore.engine.scanner;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.nazarius.VovkDataCore.annotations.Column;
import org.nazarius.VovkDataCore.annotations.EmbeddedId;
import org.nazarius.VovkDataCore.annotations.Entity;
import org.nazarius.VovkDataCore.annotations.JoinColumn;
import org.nazarius.VovkDataCore.annotations.ManyToOne;
import org.nazarius.VovkDataCore.annotations.MapsId;
import org.nazarius.VovkDataCore.annotations.OneToMany;
import org.nazarius.VovkDataCore.annotations.OneToOne;
import org.nazarius.VovkDataCore.annotations.PrimaryKey;
import org.nazarius.VovkDataCore.annotations.Validate;
import org.nazarius.VovkDataCore.api.EntityScanner;
import org.nazarius.VovkDataCore.enums.GenerationType;
import org.nazarius.VovkDataCore.enums.RelationType;
import org.nazarius.VovkDataCore.metadata.ColumnMetadata;
import org.nazarius.VovkDataCore.metadata.CompositeKeyMetadata;
import org.nazarius.VovkDataCore.metadata.JoinColumnMetadata;
import org.nazarius.VovkDataCore.metadata.KeyPartMetadata;
import org.nazarius.VovkDataCore.metadata.RelationMetadata;
import org.nazarius.VovkDataCore.metadata.TableMetadata;
import org.nazarius.VovkDataCore.metadata.ValidationMetadata;

public class DefaultEntityScanner implements EntityScanner {

    private static final DefaultEntityScanner INSTANCE = new DefaultEntityScanner();

    private static final ClassValue<TableMetadata<?>> METADATA = new ClassValue<>() {
        @Override
        protected TableMetadata<?> computeValue(Class<?> clazz) {
            return readMetadata(clazz);
        }
    };

    private static final List<Class<? extends Annotation>> RELATIONS =
            List.of(OneToOne.class, ManyToOne.class, OneToMany.class);

    private DefaultEntityScanner() {}

    public static DefaultEntityScanner getInstance() {
        return INSTANCE;
    }

    @Override
    public <T> TableMetadata<T> scan(Class<T> clazz) {
        return scanStatic(clazz);
    }

    @SuppressWarnings("unchecked")
    public static <T> TableMetadata<T> scanStatic(Class<T> clazz) {
        return (TableMetadata<T>) METADATA.get(clazz);
    }

    private static <T> TableMetadata<T> readMetadata(Class<T> clazz) {
        Map<String, ColumnMetadata> columns = new LinkedHashMap<>();
        Map<String, RelationMetadata> relations = new LinkedHashMap<>();

        List<Field> fields = getFields(clazz);
        CompositeKeyMetadata compositeKey = findCompositeKey(clazz, fields);

        for (Field field : fields) {
            String name = field.getName();
            relations.remove(name);

            if (field.isAnnotationPresent(EmbeddedId.class)) {
                compositeKey
                        .getParts()
                        .forEach(
                                part -> columns.put(name + "." + part.getField().getName(), part));
                continue;
            }
            if (!isRelation(field)) {
                columns.put(name, toColumn(field));
                continue;
            }

            RelationMetadata relation = toRelation(clazz, field, compositeKey);
            relations.put(name, relation);
            // A foreign key that is part of the primary key is already among the columns
            if (relation.isOwner() && relation.getJoinColumn().getKeyPart() == null) {
                columns.put(name, relation.getJoinColumn());
            } else {
                columns.remove(name);
            }
        }

        ColumnMetadata primaryKey = compositeKey != null ? compositeKey : findSimpleKey(clazz, columns.values());
        requireUniqueJoinColumns(clazz, columns.values());
        return new TableMetadata<>(
                getTableName(clazz),
                Collections.unmodifiableMap(columns),
                List.copyOf(relations.values()),
                primaryKey,
                clazz);
    }

    private static ColumnMetadata findSimpleKey(Class<?> clazz, Collection<ColumnMetadata> columns) {
        List<ColumnMetadata> keys =
                columns.stream().filter(ColumnMetadata::isPrimaryKey).toList();
        if (keys.size() > 1) {
            throw new IllegalStateException(clazz.getSimpleName()
                    + " has more than one @PrimaryKey. Use an @EmbeddedId for a key of several columns");
        }
        return keys.isEmpty() ? null : keys.getFirst();
    }

    private static CompositeKeyMetadata findCompositeKey(Class<?> clazz, List<Field> fields) {
        List<Field> keys = fields.stream()
                .filter(field -> field.isAnnotationPresent(EmbeddedId.class))
                .toList();
        if (keys.isEmpty()) {
            return null;
        }

        Field field = keys.getFirst();
        String description = "The @EmbeddedId " + clazz.getSimpleName() + "." + field.getName();
        if (keys.size() > 1 || fields.stream().anyMatch(other -> other.isAnnotationPresent(PrimaryKey.class))) {
            throw new IllegalStateException(description + " must be the only primary key");
        }
        if (field.isAnnotationPresent(Column.class) || isRelation(field)) {
            throw new IllegalStateException(description + " cannot be a @Column or a relationship itself");
        }

        Class<?> type = field.getType();
        List<Field> parts = getFields(type);
        if (parts.isEmpty()) {
            throw new IllegalStateException(description + " has no fields in " + type.getSimpleName());
        }
        for (Field part : parts) {
            if (isRelation(part)
                    || part.isAnnotationPresent(PrimaryKey.class)
                    || part.isAnnotationPresent(EmbeddedId.class)) {
                throw new IllegalStateException(description + " can only have plain columns, unlike "
                        + type.getSimpleName() + "." + part.getName());
            }
        }
        requireKeyClass(type, description);
        return new CompositeKeyMetadata(
                field, parts.stream().map(DefaultEntityScanner::toColumn).toList());
    }

    private static void requireKeyClass(Class<?> type, String description) {
        try {
            if (type.getMethod("equals", Object.class).getDeclaringClass() == Object.class
                    || type.getMethod("hashCode").getDeclaringClass() == Object.class) {
                throw new IllegalStateException(description + " needs equals and hashCode in " + type.getSimpleName()
                        + ", or two equal keys would not match. A record has them already");
            }
            if (!type.isRecord()) {
                type.getDeclaredConstructor();
            }
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(
                    description + " needs a no-argument constructor in " + type.getSimpleName(), e);
        }
    }

    private static void requireUniqueJoinColumns(Class<?> clazz, Collection<ColumnMetadata> columns) {
        for (ColumnMetadata joinColumn : columns) {
            for (ColumnMetadata other : columns) {
                if ((joinColumn instanceof JoinColumnMetadata || joinColumn instanceof KeyPartMetadata)
                        && other != joinColumn
                        && other.getColumnName().equalsIgnoreCase(joinColumn.getColumnName())) {
                    throw new IllegalStateException("Column " + joinColumn.getColumnName() + " of "
                            + clazz.getSimpleName() + " is mapped twice: by "
                            + joinColumn.getField().getName() + " and by "
                            + other.getField().getName()
                            + ". A relationship that is part of an @EmbeddedId needs @MapsId");
                }
            }
        }
    }

    private static String getTableName(Class<?> clazz) {
        Entity table = clazz.getAnnotation(Entity.class);

        if (table != null && !table.name().isBlank()) {
            return table.name();
        }

        return clazz.getSimpleName();
    }

    // Inherited fields come first; a subclass field replaces a parent field with the same name
    private static List<Field> getFields(Class<?> clazz) {
        List<Field> fields = new ArrayList<>();

        // JDK parents are skipped: their internals are not data and are closed to reflection
        for (Class<?> type = clazz; type != null && !type.getName().startsWith("java."); type = type.getSuperclass()) {
            fields.addAll(0, Arrays.asList(type.getDeclaredFields()));
        }

        fields.removeIf(field -> Modifier.isStatic(field.getModifiers())
                || Modifier.isTransient(field.getModifiers())
                || field.isSynthetic());
        fields.forEach(field -> field.setAccessible(true));
        return fields;
    }

    private static ColumnMetadata toColumn(Field field) {
        boolean nullable = true;
        boolean unique = false;
        int length = 255;
        String name = field.getName();

        Column column = field.getAnnotation(Column.class);
        if (column != null) {
            if (!column.name().isBlank()) {
                name = column.name();
            }
            nullable = column.nullable();
            unique = column.unique();
            length = column.length();
        }

        PrimaryKey primaryKey = field.getAnnotation(PrimaryKey.class);
        GenerationType generationType = primaryKey != null ? primaryKey.strategy() : GenerationType.NONE;

        return new ColumnMetadata(
                name,
                nullable,
                unique,
                length,
                primaryKey != null,
                generationType,
                getValidationMetadata(field),
                field);
    }

    private static boolean isRelation(Field field) {
        return RELATIONS.stream().anyMatch(field::isAnnotationPresent);
    }

    private static RelationMetadata toRelation(Class<?> clazz, Field field, CompositeKeyMetadata compositeKey) {
        String description = clazz.getSimpleName() + "." + field.getName();

        if (RELATIONS.stream().filter(field::isAnnotationPresent).count() > 1) {
            throw new IllegalStateException("Relationship " + description + " has more than one type");
        }
        if (field.isAnnotationPresent(PrimaryKey.class) || field.isAnnotationPresent(Column.class)) {
            throw new IllegalStateException(
                    "Relationship " + description + " cannot be a @PrimaryKey or @Column, use @JoinColumn");
        }

        OneToMany oneToMany = field.getAnnotation(OneToMany.class);
        if (oneToMany != null) {
            requireNoJoinColumn(field, description);
            if (oneToMany.mappedBy().isBlank()) {
                throw new IllegalStateException("Relationship " + description + " has an empty mappedBy");
            }
            Class<?> target = getElementType(field, description);
            return new RelationMetadata(
                    clazz,
                    field,
                    RelationType.ONE_TO_MANY,
                    target,
                    oneToMany.fetch(),
                    Set.copyOf(Arrays.asList(oneToMany.cascade())),
                    oneToMany.mappedBy(),
                    null,
                    () -> scanStatic(target));
        }

        Class<?> target = field.getType();
        ManyToOne manyToOne = field.getAnnotation(ManyToOne.class);
        if (manyToOne != null) {
            return new RelationMetadata(
                    clazz,
                    field,
                    RelationType.MANY_TO_ONE,
                    target,
                    manyToOne.fetch(),
                    Set.copyOf(Arrays.asList(manyToOne.cascade())),
                    "",
                    toJoinColumn(field, description, manyToOne.optional(), false, compositeKey),
                    () -> scanStatic(target));
        }

        OneToOne oneToOne = field.getAnnotation(OneToOne.class);
        boolean owner = oneToOne.mappedBy().isBlank();
        if (!owner) {
            requireNoJoinColumn(field, description);
        }
        return new RelationMetadata(
                clazz,
                field,
                RelationType.ONE_TO_ONE,
                target,
                oneToOne.fetch(),
                Set.copyOf(Arrays.asList(oneToOne.cascade())),
                oneToOne.mappedBy(),
                owner ? toJoinColumn(field, description, oneToOne.optional(), true, compositeKey) : null,
                () -> scanStatic(target));
    }

    private static void requireNoJoinColumn(Field field, String description) {
        if (field.isAnnotationPresent(JoinColumn.class) || field.isAnnotationPresent(MapsId.class)) {
            throw new IllegalStateException("Relationship " + description
                    + " has both mappedBy and @JoinColumn or @MapsId, but only the other side has the column");
        }
    }

    private static JoinColumnMetadata toJoinColumn(
            Field field, String description, boolean optional, boolean unique, CompositeKeyMetadata compositeKey) {
        Class<?> target = field.getType();
        if (getFields(target).stream().anyMatch(candidate -> candidate.isAnnotationPresent(EmbeddedId.class))) {
            throw new IllegalStateException("Relationship " + description + " refers to " + target.getSimpleName()
                    + ", which has a composite key. A foreign key of several columns is not supported");
        }

        // Only the key is read here: scanning the whole target could lead back to this class
        ColumnMetadata targetKey = getFields(target).stream()
                .filter(candidate -> candidate.isAnnotationPresent(PrimaryKey.class))
                .findFirst()
                .map(DefaultEntityScanner::toColumn)
                .orElseThrow(() -> new IllegalStateException("Relationship " + description + " refers to "
                        + target.getSimpleName() + ", which has no primary key"));

        JoinColumn joinColumn = field.getAnnotation(JoinColumn.class);
        String name = joinColumn != null && !joinColumn.name().isBlank() ? joinColumn.name() : null;

        KeyPartMetadata keyPart = findKeyPart(field, description, compositeKey);
        if (keyPart != null) {
            if (name != null && !name.equalsIgnoreCase(keyPart.getColumnName())) {
                throw new IllegalStateException("Relationship " + description + " has the @JoinColumn " + name
                        + ", but its @MapsId refers to the column " + keyPart.getColumnName());
            }
            name = keyPart.getColumnName();
        } else if (name == null) {
            name = field.getName() + "_" + targetKey.getColumnName();
        }
        return new JoinColumnMetadata(
                name, optional, unique && keyPart == null, getValidationMetadata(field), field, targetKey, keyPart);
    }

    private static KeyPartMetadata findKeyPart(Field field, String description, CompositeKeyMetadata compositeKey) {
        MapsId mapsId = field.getAnnotation(MapsId.class);
        if (mapsId == null) {
            return null;
        }
        if (compositeKey == null) {
            throw new IllegalStateException(
                    "Relationship " + description + " has @MapsId, but there is no @EmbeddedId");
        }
        return compositeKey.getParts().stream()
                .filter(part -> part.getField().getName().equals(mapsId.value()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Relationship " + description + " has @MapsId(\""
                        + mapsId.value() + "\"), but " + compositeKey.getType().getSimpleName()
                        + " has no such field"));
    }

    private static Class<?> getElementType(Field field, String description) {
        boolean supported = Set.of(Collection.class, List.class, Set.class).contains(field.getType());

        if (supported
                && field.getGenericType() instanceof ParameterizedType type
                && type.getActualTypeArguments()[0] instanceof Class<?> element) {
            return element;
        }
        throw new IllegalStateException("Relationship " + description
                + " must be a List, Set or Collection of an entity class, such as List<Order>");
    }

    private static ValidationMetadata getValidationMetadata(Field field) {
        Validate v = field.getAnnotation(Validate.class);
        if (v == null) {
            return null;
        }

        return new ValidationMetadata(
                v.notNull(),
                v.notEmpty(),
                v.notBlank(),
                v.min() != Long.MIN_VALUE ? v.min() : null,
                v.max() != Long.MAX_VALUE ? v.max() : null,
                v.positive(),
                v.negative(),
                v.minLength() > 0 ? v.minLength() : null,
                v.maxLength() < Integer.MAX_VALUE ? v.maxLength() : null,
                v.pattern().isBlank() ? null : v.pattern(),
                v.email(),
                v.url(),
                v.uuid(),
                v.past(),
                v.future());
    }
}
