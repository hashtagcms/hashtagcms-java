package org.hashtagcms.core.repo;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Only the named parameters a query actually uses are bound (Hibernate 6 rejects the rest). */
class GenericQueryRepositoryParamsTest {

    @Test
    void keepsOnlyNamesUsedInTheQuery() {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("id", 5);
        args.put("slug", "x");          // used only in the module's service URL
        args.put("categoryId", 9);

        Map<String, Object> used = GenericQueryRepository.usedParameters(
                "SELECT * FROM pages WHERE id = :id AND category_id = :categoryId", args);

        assertThat(used).containsOnlyKeys("id", "categoryId");
    }

    @Test
    void castsAndPrefixesAreNotParameters() {
        Map<String, Object> args = Map.of("id", 1, "idx", 2, "text", "t");
        Map<String, Object> used = GenericQueryRepository.usedParameters(
                "SELECT id::text FROM t WHERE idx = :idx", args);
        assertThat(used).containsOnlyKeys("idx");
    }

    @Test
    void nullOrEmptyArgs() {
        assertThat(GenericQueryRepository.usedParameters("SELECT 1", null)).isEmpty();
        assertThat(GenericQueryRepository.usedParameters("SELECT 1 WHERE a = :a", Map.of())).isEmpty();
    }
}
