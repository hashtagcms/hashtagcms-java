package org.hashtagcms.admin.util.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.admin.util.validation.rules.MaxRule;
import org.hashtagcms.admin.util.validation.rules.RegexRule;
import org.hashtagcms.admin.util.validation.rules.RequiredRule;
import org.hashtagcms.admin.util.validation.rules.UniqueRule;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.JdbcTemplate;

/** Laravel-style rules in the Java validator: rule lists, Rule.unique(...) and regex. */
class RuleUniqueTest {

    /** Answers the count and remembers the query. */
    static class FakeJdbc extends JdbcTemplate {
        String sql;
        Object[] args;
        int answer;

        @Override
        @SuppressWarnings("unchecked")
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            this.sql = sql;
            this.args = args;
            return (T) Integer.valueOf(answer);
        }
    }

    private final FakeJdbc jdbc = new FakeJdbc();
    private final HashtagCmsValidator validator = new HashtagCmsValidator(
            List.of(new RequiredRule(), new MaxRule(), new RegexRule(), new UniqueRule(jdbc)), new StaticMessageSource());

    private static String plain(String sql) {
        return sql.replace("`", "").replace("\"", "");
    }

    @Test
    void uniqueChecksTheFieldColumnWithConditionsAndIgnoresTheEditedRow() {
        jdbc.answer = 1;
        var result = validator.validate(Map.of("alias", "BASIC"), Map.of("alias", List.of("required", "max:60",
                Rule.unique("themes").where("site_id", 2L).whereNull("deleted_at").ignore(7L))));
        assertThat(result.getErrors()).containsEntry("alias", "The alias has already been taken.");
        assertThat(plain(jdbc.sql)).isEqualTo("SELECT COUNT(*) FROM themes WHERE alias = ? AND site_id = ? AND deleted_at IS NULL AND id <> ?");
        assertThat(jdbc.args).containsExactly("BASIC", 2L, 7L);
    }

    @Test
    void aNewRecordIgnoresNothingAndAFreeValuePasses() {
        jdbc.answer = 0;
        var result = validator.validate(Map.of("alias", "X"), Map.of("alias", List.of(Rule.unique("hooks").whereNull("deleted_at").ignore(null))));
        assertThat(result.fails()).isFalse();
        assertThat(plain(jdbc.sql)).doesNotContain("id <>");
        assertThat(jdbc.args).containsExactly("X");
    }

    @Test
    void whereOrEmptyMatchesNullForAnEmptyValueAndReservedNamesAreQuoted() {
        jdbc.answer = 0;
        validator.validate(Map.of("name", "title"), Map.of("name", List.of(
                Rule.unique("module_props").where("module_id", 1L).whereOrEmpty("group", null).whereNull("deleted_at").ignore(5L))));
        assertThat(jdbc.sql).doesNotContain(" group,").contains("COALESCE(");
        assertThat(plain(jdbc.sql)).contains("COALESCE(group, '') = ?");
        assertThat(jdbc.args).containsExactly("title", 1L, "", 5L);
    }

    @Test
    void customMessagesAndRulesRunInOrderStoppingAtTheFirstError() {
        jdbc.answer = 1;
        jdbc.sql = null;
        var result = validator.validate(Map.of("link_rewrite", "web-app"),
                Map.of("link_rewrite", List.of("required", "regex:/^\\w+$/", Rule.unique("platforms"))),
                Map.of("link_rewrite.regex", "Letters only."));
        assertThat(result.getErrors()).containsEntry("link_rewrite", "Letters only.");
        assertThat(jdbc.sql).isNull(); // unique never ran

        result = validator.validate(Map.of("link_rewrite", "web"),
                Map.of("link_rewrite", List.of("required", "regex:/^\\w+$/", Rule.unique("platforms"))),
                Map.of("link_rewrite.unique", "The link rewrite \"web\" is already used."));
        assertThat(result.getErrors()).containsEntry("link_rewrite", "The link rewrite \"web\" is already used.");
    }

    @Test
    void stringRulesStillWorkAndBadNamesAreRefused() {
        assertThat(validator.validate(Map.of("name", ""), Map.of("name", "required|max:5")).getErrors()).containsKey("name");
        assertThatThrownBy(() -> validator.validate(Map.of("a", "x"), Map.of("a", List.of(Rule.unique("users; DROP")))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
