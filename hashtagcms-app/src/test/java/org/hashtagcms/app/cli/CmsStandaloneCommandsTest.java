package org.hashtagcms.app.cli;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class CmsStandaloneCommandsTest {

    private final CmsStandaloneCommands commands = new CmsStandaloneCommands();

    @Test
    void writesRemoteModeIntoEnv(@TempDir Path dir) throws Exception {
        Path env = dir.resolve(".env");
        String out = commands.setupStandalone("https://admin.example.com/hashtag-cms/", "k3y", env.toString(), false);
        assertThat(out).contains("Updated");
        assertThat(Files.readString(env))
                .contains("HTCMS_FRONTEND_DATA_MODE=remote")
                .contains("HTCMS_FRONTEND_DATA_API_BASE_URL=https://admin.example.com/hashtag-cms\n")
                .contains("HTCMS_API_INTERNAL_KEY=k3y");
        assertThat(out).doesNotContain("k3y");
    }

    @Test
    void refusesToOverwriteWithoutForce(@TempDir Path dir) throws Exception {
        Path env = Files.writeString(dir.resolve(".env"), "HTCMS_FRONTEND_DATA_MODE=local\n");
        assertThat(commands.setupStandalone("https://a.example.com", null, env.toString(), false)).contains("--force");
        assertThat(Files.readString(env)).isEqualTo("HTCMS_FRONTEND_DATA_MODE=local\n");
        commands.setupStandalone("https://a.example.com", null, env.toString(), true);
        assertThat(Files.readString(env)).contains("HTCMS_FRONTEND_DATA_MODE=remote");
    }

    @Test
    void validatesTheApiUrl() {
        assertThat(commands.setupStandalone(null, null, ".env", false)).contains("--api-url");
        assertThat(commands.setupStandalone("ftp://x", null, ".env", false)).contains("http");
    }
}
