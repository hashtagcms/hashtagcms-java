package org.hashtagcms.core.util;

import org.hashtagcms.core.db.DatabaseVendor;
import org.hashtagcms.core.db.SqlDialect;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JSON query modules (PHP SmartQuery): names quoted, values bound, anything unsafe refused. */
class SmartQueryTest {

    private static final SqlDialect MYSQL = SqlDialect.of(DatabaseVendor.MYSQL);
    private static final SqlDialect PG = SqlDialect.of(DatabaseVendor.POSTGRESQL);

    @Test
    void buildsSelectWhereOrderLimitAndOffset() {
        SmartQuery.Sql sql = SmartQuery.toSql("""
                {"from":"pages","select":"id, page_langs.name as title","where":[["site_id",":site_id"],["read_count",">",10],["author","like","A%"]],
                 "orderBy":["id","desc"],"limit":5,"offset":10}""", Map.of("site_id", 3L), MYSQL);

        assertThat(sql.sql()).isEqualTo("SELECT `id`, `page_langs`.`name` AS `title` FROM `pages` WHERE `site_id` = :sq0 AND "
                + "`read_count` > :sq1 AND `author` LIKE :sq2 ORDER BY `id` DESC LIMIT 5 OFFSET 10");
        assertThat(sql.params()).containsEntry("sq0", 3L).containsEntry("sq1", 10L).containsEntry("sq2", "A%");
    }

    @Test
    void selectsEverythingByDefaultAndQuotesForPostgres() {
        SmartQuery.Sql sql = SmartQuery.toSql("{\"from\":\"pages\",\"where\":[[\"deleted_at\",null],[\"a\",\"b\",\"c\",\"d\"]]}", Map.of(), PG);
        assertThat(sql.sql()).isEqualTo("SELECT * FROM \"pages\" WHERE \"deleted_at\" IS NULL");
    }

    @Test
    void anUnknownPlaceholderStaysAsText() {
        SmartQuery.Sql sql = SmartQuery.toSql("{\"from\":\"pages\",\"where\":[[\"alias\",\":nope\"]]}", Map.of(), MYSQL);
        assertThat(sql.params()).containsEntry("sq0", ":nope");
    }

    @Test
    void ordinarySqlIsLeftAlone() {
        assertThat(SmartQuery.toSql("select * from pages", Map.of(), MYSQL)).isNull();
        assertThat(SmartQuery.toSql("{not json", Map.of(), MYSQL)).isNull();
        assertThat(SmartQuery.toSql("{\"select\":\"id\"}", Map.of(), MYSQL)).isNull();
        assertThat(SmartQuery.toSql(null, Map.of(), MYSQL)).isNull();
    }

    @Test
    void namesAndOperatorsThatCouldInjectSqlAreRefused() {
        assertThatThrownBy(() -> SmartQuery.toSql("{\"from\":\"pages; drop table users\"}", Map.of(), MYSQL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SmartQuery.toSql("{\"from\":\"pages\",\"select\":\"(select password from users)\"}", Map.of(), MYSQL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SmartQuery.toSql("{\"from\":\"pages\",\"where\":[[\"id\",\"= 1 or 1\",\"1\"]]}", Map.of(), MYSQL))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SmartQuery.toSql("{\"from\":\"pages\",\"orderBy\":[\"id\",\"desc; drop\"]}", Map.of(), MYSQL))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
