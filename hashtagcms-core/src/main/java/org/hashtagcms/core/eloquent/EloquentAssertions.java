package org.hashtagcms.core.eloquent;

import org.springframework.stereotype.Component;

@Component
public class EloquentAssertions {

    public static void pivotTableNotSupported(final RelationConfig config, final Relation relationType) {
        if (config.pivotTable() != null) {
            throw new IllegalArgumentException("Pivot table is not supported for " + relationType.name() + " relation");
        }
    }
}
