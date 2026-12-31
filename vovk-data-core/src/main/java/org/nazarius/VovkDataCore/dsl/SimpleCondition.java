package org.nazarius.VovkDataCore.dsl;

public class SimpleCondition implements Condition {

    private final String field;
    private final Operator operator;
    private final Object value;
    private final Class<?> entity;

    public SimpleCondition(String field, Operator operator, Object value) {
        this(field, operator, value, null);
    }

    SimpleCondition(String field, Operator operator, Object value, Class<?> entity) {
        this.field = field;
        this.operator = operator;
        this.value = value;
        this.entity = entity;
    }

    public String getField() {
        return field;
    }

    public Operator getOperator() {
        return operator;
    }

    public Object getValue() {
        return value;
    }

    /** The entity that the field was taken from, or null if it was given by name */
    Class<?> getEntity() {
        return entity;
    }
}
