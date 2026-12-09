package org.hashtagcms.app.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CmsVersionCommandsTest {

    private final CmsVersionCommands commands = new CmsVersionCommands();

    @Test
    void bumpsBothByDefaultAndKeepsCommentsAndOtherKeys(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve("application.properties"), "server.port=8082\n# htcms.frontend.version=20261205\nhtcms.admin.version=old\n");
        String out = commands.versionBump(false, false, "r5", false, env.toString());
        assertThat(out).contains("htcms.frontend.version: (none) -> r5").contains("htcms.admin.version: old -> r5").contains("restart");
        assertThat(Files.readString(env))
                .isEqualTo("server.port=8082\n# htcms.frontend.version=20261205\nhtcms.admin.version=r5\nhtcms.frontend.version=r5\n");
    }

    @Test
    void bumpsOnlyTheOneAskedFor(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve("application.properties"), "htcms.frontend.version=1\nhtcms.admin.version=1\n");
        commands.versionBump(true, false, "2", false, env.toString());
        assertThat(Files.readString(env)).isEqualTo("htcms.frontend.version=2\nhtcms.admin.version=1\n");
        commands.versionBump(false, true, "3", false, env.toString());
        assertThat(Files.readString(env)).isEqualTo("htcms.frontend.version=2\nhtcms.admin.version=3\n");
    }

    @Test
    void showsWithoutChanging(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve("application.properties"), "htcms.frontend.version=\"a1\"\n");
        assertThat(commands.versionBump(false, false, null, true, env.toString())).isEqualTo("htcms.frontend.version=a1\nhtcms.admin.version=");
        assertThat(Files.readString(env)).isEqualTo("htcms.frontend.version=\"a1\"\n");
    }

    @Test
    void refusesValuesThatCouldBreakTheFile(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve("application.properties"), "htcms.frontend.version=1\n");
        assertThat(commands.versionBump(false, false, "1\nspring.datasource.url=x", false, env.toString())).contains("may only contain");
        assertThat(commands.versionBump(false, false, "a b", false, env.toString())).contains("may only contain");
        assertThat(Files.readString(env)).isEqualTo("htcms.frontend.version=1\n");
    }

    @Test
    void defaultValueIsTheDateAndNeverTheSameTwice() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 5, 9, 41, 7);
        assertThat(CmsVersionCommands.nextVersion("", now)).isEqualTo("051220260941");
        assertThat(CmsVersionCommands.nextVersion("051220260941", now)).isEqualTo("05122026094107");
    }
}
