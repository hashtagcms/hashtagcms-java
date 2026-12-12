package org.hashtagcms.core.model;

import org.hibernate.annotations.SQLRestriction;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AssignableTypeFilter;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Every entity with deleted_at hides soft-deleted rows, like PHP's SoftDeletes (a new entity must not forget it). */
class SoftDeleteRestrictionTest {

    @Test
    void everyCrudTimePropEntityHidesDeletedRows() throws Exception {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AssignableTypeFilter(CrudTimeProp.class));
        List<String> missing = new ArrayList<>();
        int checked = 0;
        for (var bd : scanner.findCandidateComponents("org.hashtagcms.core.model")) {
            Class<?> type = Class.forName(bd.getBeanClassName());
            if (type == CrudTimeProp.class || !type.isAnnotationPresent(jakarta.persistence.Entity.class)) continue;
            checked++;
            SQLRestriction r = type.getAnnotation(SQLRestriction.class);
            if (r == null || !r.value().contains("deleted_at IS NULL")) missing.add(type.getSimpleName());
        }
        assertThat(checked).isGreaterThan(30);
        assertThat(missing).isEmpty();
    }
}
