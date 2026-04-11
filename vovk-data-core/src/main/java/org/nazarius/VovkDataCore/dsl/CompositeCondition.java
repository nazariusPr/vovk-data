package org.nazarius.VovkDataCore.dsl;

import java.util.Arrays;
import java.util.List;

public class CompositeCondition implements Condition {

    public enum Type {
        AND,
        OR
    }

    private final Type type;
    private final List<Condition> conditions;

    public CompositeCondition(Type type, List<Condition> conditions) {
        this.type = type;
        this.conditions = conditions;
    }

    public static CompositeCondition and(Condition... conditions) {
        return new CompositeCondition(Type.AND, Arrays.asList(conditions));
    }

    public static CompositeCondition or(Condition... conditions) {
        return new CompositeCondition(Type.OR, Arrays.asList(conditions));
    }

    public Type getType() {
        return type;
    }

    public List<Condition> getConditions() {
        return conditions;
    }
}
