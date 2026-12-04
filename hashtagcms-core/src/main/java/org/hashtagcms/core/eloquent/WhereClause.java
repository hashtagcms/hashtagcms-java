package org.hashtagcms.core.eloquent;

import java.util.Objects;

public record WhereClause (
        String column,
        Operator operator,
        Object value){

    public WhereClause {
        Objects.requireNonNull(column, "column cannot be null");
        Objects.requireNonNull(operator, "operator cannot be null");

        if (shouldNotBeNullFor(operator)) {
            Objects.requireNonNull(value, "value cannot be null");
        }
    }

    private boolean shouldNotBeNullFor(Operator operator) {
        boolean notRequired = operator.equals(Operator.IS_NOT_NULL) || operator.equals(Operator.IS_NULL);
        return !notRequired;
    }
}
