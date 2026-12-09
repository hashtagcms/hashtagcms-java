package org.hashtagcms.app.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class CmsStandaloneCommandsTest {

    private final CmsStandaloneCommands commands = new CmsStandaloneCommands();

    @Test
    void writesApiModeIntoTheProperties(@TempDir Path dir) throws Exception {
        Path env = dir.resolve("application.properties");
        String out = commands.setupStandalone("https://admin.example.com/hashtag-cms/", "k3y", env.toString(), false);
        assertThat(out).contains("Updated");
        assertThat(Files.readString(env))
                .contains("htcms.frontend.data.mode=api")
                .contains("htcms.frontend.data.api-base-url=https://admin.example.com/hashtag-cms\n")
                .contains("htcms.api.internal-key=k3y");
        assertThat(out).doesNotContain("k3y");
    }

    @Test
    void refusesToOverwriteWithoutForce(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve("application.properties"), "htcms.frontend.data.mode=database\n");
        assertThat(commands.setupStandalone("https://a.example.com", null, env.toString(), false)).contains("--force");
        assertThat(Files.readString(env)).isEqualTo("htcms.frontend.data.mode=database\n");
        commands.setupStandalone("https://a.example.com", null, env.toString(), true);
        assertThat(Files.readString(env)).contains("htcms.frontend.data.mode=api");
    }

    @Test
    void validatesTheApiUrl() {
        assertThat(commands.setupStandalone(null, null, null, false)).contains("--api-url");
        assertThat(commands.setupStandalone("ftp://x", null, null, false)).contains("http");
    }
}
