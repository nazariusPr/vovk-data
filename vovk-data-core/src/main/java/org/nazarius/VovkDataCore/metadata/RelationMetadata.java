package org.nazarius.VovkDataCore.metadata;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Supplier;
import org.nazarius.VovkDataCore.engine.relation.LazyEntities;
import org.nazarius.VovkDataCore.enums.CascadeType;
import org.nazarius.VovkDataCore.enums.FetchType;
import org.nazarius.VovkDataCore.enums.RelationType;

/** One side of a relationship between two entities */
public class RelationMetadata {
    private final Class<?> sourceClass;
    private final Field field;
    private final RelationType type;
    private final Class<?> targetClass;
    private final FetchType fetchType;
    private final Set<CascadeType> cascadeTypes;
    private final String mappedBy;
    private final JoinColumnMetadata joinColumn;
    // Resolved on demand, because related entities usually refer to each other
    private final Supplier<TableMetadata<?>> target;

    public RelationMetadata(
            Class<?> sourceClass,
            Field field,
            RelationType type,
            Class<?> targetClass,
            FetchType fetchType,
            Set<CascadeType> cascadeTypes,
            String mappedBy,
            JoinColumnMetadata joinColumn,
            Supplier<TableMetadata<?>> target) {
        this.sourceClass = sourceClass;
        this.field = field;
        this.type = type;
        this.targetClass = targetClass;
        this.fetchType = fetchType;
        this.cascadeTypes = cascadeTypes;
        this.mappedBy = mappedBy;
        this.joinColumn = joinColumn;
        this.target = target;
    }

    /** Whether this side stores the foreign key */
    public boolean isOwner() {
        return joinColumn != null;
    }

    /** Whether the field holds a collection of entities instead of a single one */
    public boolean isCollection() {
        return type == RelationType.ONE_TO_MANY;
    }

    public RelationType getType() {
        return type;
    }

    public boolean isLazy() {
        return fetchType == FetchType.LAZY;
    }

    public boolean cascades(CascadeType type) {
        return cascadeTypes.contains(type) || cascadeTypes.contains(CascadeType.ALL);
    }

    public Field getField() {
        return field;
    }

    /** The foreign key column; null unless this side is the owner */
    public JoinColumnMetadata getJoinColumn() {
        return joinColumn;
    }

    public TableMetadata<?> getTarget() {
        return target.get();
    }

    /** The same relationship seen from the related entity; null if only the owning side declares it */
    public RelationMetadata getOppositeSide() {
        for (RelationMetadata other : getTarget().getRelations()) {
            if (isOwner() ? isOppositeOf(other, this) : isOppositeOf(this, other)) {
                return other;
            }
        }

        if (!isOwner()) {
            String annotation = isCollection() ? "@ManyToOne" : "@OneToOne";
            throw new IllegalStateException("Relationship " + this + " is mapped by \"" + mappedBy + "\", but "
                    + getTarget().getClazz().getSimpleName() + " has no owning " + annotation
                    + " field with that name and type " + sourceClass.getSimpleName());
        }
        return null;
    }

    private static boolean isOppositeOf(RelationMetadata inverse, RelationMetadata owner) {
        RelationType expected = inverse.isCollection() ? RelationType.MANY_TO_ONE : RelationType.ONE_TO_ONE;

        return !inverse.isOwner()
                && owner.isOwner()
                && owner.type == expected
                && inverse.mappedBy.equals(owner.field.getName())
                && inverse.targetClass.isAssignableFrom(owner.sourceClass)
                && owner.targetClass.isAssignableFrom(inverse.sourceClass);
    }

    /** An empty collection that fits the field */
    public Collection<Object> newCollection() {
        return field.getType() == Set.class ? new LinkedHashSet<>() : new ArrayList<>();
    }

    /** The content of the field: an entity, or a collection of them */
    public Object getRelated(Object entity) {
        try {
            return field.get(LazyEntities.unwrap(entity));
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Failed to access field " + field.getName(), e);
        }
    }

    public void setRelated(Object entity, Object related) {
        try {
            field.set(LazyEntities.unwrap(entity), related);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Failed to access field " + field.getName(), e);
        }
    }

    @Override
    public String toString() {
        return sourceClass.getSimpleName() + "." + field.getName();
    }
}
