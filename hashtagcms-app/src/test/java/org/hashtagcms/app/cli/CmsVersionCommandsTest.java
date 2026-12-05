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
        Path env = Files.writeString(dir.resolve(".env"), "APP_PORT=8082\n# FE_RESOURCE_VERSION=20261205\nBE_RESOURCE_VERSION=old\n");
        String out = commands.versionBump(false, false, "r5", false, env.toString());
        assertThat(out).contains("FE_RESOURCE_VERSION: (none) -> r5").contains("BE_RESOURCE_VERSION: old -> r5").contains("restart");
        assertThat(Files.readString(env))
                .isEqualTo("APP_PORT=8082\n# FE_RESOURCE_VERSION=20261205\nBE_RESOURCE_VERSION=r5\nFE_RESOURCE_VERSION=r5\n");
    }

    @Test
    void bumpsOnlyTheOneAskedFor(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve(".env"), "FE_RESOURCE_VERSION=1\nBE_RESOURCE_VERSION=1\n");
        commands.versionBump(true, false, "2", false, env.toString());
        assertThat(Files.readString(env)).isEqualTo("FE_RESOURCE_VERSION=2\nBE_RESOURCE_VERSION=1\n");
        commands.versionBump(false, true, "3", false, env.toString());
        assertThat(Files.readString(env)).isEqualTo("FE_RESOURCE_VERSION=2\nBE_RESOURCE_VERSION=3\n");
    }

    @Test
    void showsWithoutChanging(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve(".env"), "FE_RESOURCE_VERSION=\"a1\"\n");
        assertThat(commands.versionBump(false, false, null, true, env.toString())).isEqualTo("FE_RESOURCE_VERSION=a1\nBE_RESOURCE_VERSION=");
        assertThat(Files.readString(env)).isEqualTo("FE_RESOURCE_VERSION=\"a1\"\n");
    }

    @Test
    void refusesValuesThatCouldBreakTheEnvFile(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve(".env"), "FE_RESOURCE_VERSION=1\n");
        assertThat(commands.versionBump(false, false, "1\nAPP_KEY=x", false, env.toString())).contains("may only contain");
        assertThat(commands.versionBump(false, false, "a b", false, env.toString())).contains("may only contain");
        assertThat(Files.readString(env)).isEqualTo("FE_RESOURCE_VERSION=1\n");
    }

    @Test
    void defaultValueIsTheDateAndNeverTheSameTwice() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 5, 9, 41, 7);
        assertThat(CmsVersionCommands.nextVersion("", now)).isEqualTo("051220260941");
        assertThat(CmsVersionCommands.nextVersion("051220260941", now)).isEqualTo("05122026094107");
    }
}
