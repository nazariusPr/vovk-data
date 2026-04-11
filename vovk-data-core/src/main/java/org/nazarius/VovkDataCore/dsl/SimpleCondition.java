package org.nazarius.VovkDataCore.dsl;

public class SimpleCondition implements Condition {

    private final String field;
    private final Operator operator;
    private final Object value;

    public SimpleCondition(String field, Operator operator, Object value) {
        this.field = field;
        this.operator = operator;
        this.value = value;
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
}
