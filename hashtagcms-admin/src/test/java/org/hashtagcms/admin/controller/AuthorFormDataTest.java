package org.hashtagcms.admin.controller;

import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.db.SqliteDataSource;
import org.hashtagcms.core.model.Permission;
import org.hashtagcms.core.model.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP AuthorController: user types come from the schema, and the form gets a hint of what each role grants. */
class AuthorFormDataTest {

    @TempDir
    Path dir;

    @Test
    void userTypesAreReadFromTheSchema() {
        assertThat(UserTypes.parse("enum('Visitor','Staff')")).containsExactly("Visitor", "Staff");
        assertThat(UserTypes.parse("CHECK (((user_type)::text = ANY ((ARRAY['Visitor'::character varying, "
                + "'Staff'::character varying, 'Partner'::character varying])::text[])))"))
                .containsExactly("Visitor", "Staff", "Partner");
        assertThat(UserTypes.sqliteCheck("CREATE TABLE \"users\" (\"user_type\" varchar(255) NOT NULL DEFAULT 'Visitor', "
                + "CONSTRAINT \"users_user_type_check\" CHECK (\"user_type\" IN ('Visitor','Staff')))"))
                .isEqualTo("'Visitor','Staff'");
        assertThat(UserTypes.parse(null)).isEmpty();
    }

    @Test
    void readsTheSqliteBaselineAndFallsBackWhenItCant() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        CmsMigrations.flyway(ds).migrate();
        assertThat(UserTypes.read(ds)).containsExactly("Visitor", "Staff");

        SqliteDataSource empty = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("empty.db"));
        assertThat(UserTypes.read(empty)).isEqualTo(UserTypes.DEFAULT);
    }

    @Test
    void rolePermissionsMapMarksSuperAdminsAndListsPermissions() {
        Permission read = new Permission();
        read.setId(1L);
        read.setName("read");
        Role superAdmin = new Role();
        superAdmin.setId(1L);
        superAdmin.setName("Super-Admin");
        superAdmin.setPermissions(List.of());
        Role editor = new Role();
        editor.setId(4L);
        editor.setName("editor");
        editor.setDescription("Edits content");
        editor.setPermissions(List.of(read));

        Map<String, Object> map = AuthorController.rolePermissionsMap(List.of(superAdmin, editor));

        @SuppressWarnings("unchecked") Map<String, Object> s = (Map<String, Object>) map.get("1");
        @SuppressWarnings("unchecked") Map<String, Object> e = (Map<String, Object>) map.get("4");
        assertThat(s).containsEntry("is_super_admin", true).containsEntry("site_access", "all").containsEntry("description", "");
        assertThat(e).containsEntry("is_super_admin", false).containsEntry("site_access", "manual")
                .containsEntry("description", "Edits content")
                .containsEntry("permissions", List.of(Map.of("id", 1L, "name", "read")));
    }
}
