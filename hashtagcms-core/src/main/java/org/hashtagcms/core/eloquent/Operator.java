package org.hashtagcms.core.eloquent;

public enum Operator {
    EQUALS("="),
    NOT_EQUALS("<>"),
    GREATER_THAN(">"),
    LESS_THAN("<"),
    GREATER_THAN_OR_EQUAL(">="),
    LESS_THAN_OR_EQUAL("<="),
    LIKE("LIKE"),
    NOT_LIKE("NOT LIKE"),
    IN("IN"),
    IS_NULL("IS NULL"),
    IS_NOT_NULL("IS NOT NULL"),
    BETWEEN("BETWEEN");

    private final String sqlOperator;

    Operator(String sqlOperator) {
        this.sqlOperator = sqlOperator;
    }

    public String getSql() {
        return this.sqlOperator;
    }
}