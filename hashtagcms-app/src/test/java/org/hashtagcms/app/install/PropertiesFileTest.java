package org.hashtagcms.app.install;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PropertiesFileTest {

    @Test
    void replacesExistingKeysInPlaceAndAppendsNewOnes() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("htcms.frontend.data.mode", "api");
        values.put("htcms.frontend.data.api-base-url", "https://api.example.com");
        String out = PropertiesFile.update("# comment\nhtcms.frontend.data.mode = database\n# htcms.frontend.data.api-base-url=\nother=1\n\n", values);
        assertThat(out).isEqualTo("# comment\nhtcms.frontend.data.mode=api\n# htcms.frontend.data.api-base-url=\nother=1\n"
                + "htcms.frontend.data.api-base-url=https://api.example.com\n");
    }

    @Test
    void readsKeyColonValueToo() {
        assertThat(PropertiesFile.value("server.port: 9090\n", "server.port")).isEqualTo("9090");
        assertThat(PropertiesFile.contains("server.port: 9090\n", "server.port")).isTrue();
        assertThat(PropertiesFile.contains("# server.port=1\nserver.portx=2\n", "server.port")).isFalse();
    }

    @Test
    void startsAnEmptyFileAndItsFolder(@TempDir Path dir) throws Exception {
        assertThat(PropertiesFile.update("", Map.of("a.b", "1"))).isEqualTo("a.b=1\n");
        Path file = dir.resolve("config/application.properties");
        PropertiesFile.update(file, Map.of("a.b", "1"));
        assertThat(Files.readString(file)).isEqualTo("a.b=1\n");
    }

    @Test
    void defaultFileFollowsTheScripts() {
        String old = System.getProperty("htcms.config-file");
        try {
            System.clearProperty("htcms.config-file");
            assertThat(PropertiesFile.defaultFile()).isEqualTo(Path.of("config/application.properties"));
            System.setProperty("htcms.config-file", "/srv/htcms/config/application.properties");
            assertThat(PropertiesFile.defaultFile()).isEqualTo(Path.of("/srv/htcms/config/application.properties"));
        } finally {
            if (old == null) System.clearProperty("htcms.config-file"); else System.setProperty("htcms.config-file", old);
        }
    }
}
