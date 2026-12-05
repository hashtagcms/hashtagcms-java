package org.hashtagcms.app.install;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EnvFileTest {

    @Test
    void replacesExistingKeysInPlaceAndAppendsNewOnes() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("HTCMS_FRONTEND_DATA_MODE", "remote");
        values.put("HTCMS_FRONTEND_DATA_API_BASE_URL", "https://api.example.com");
        String out = EnvFile.update("# comment\nHTCMS_FRONTEND_DATA_MODE=local\nOTHER=1\n\n", values);
        assertThat(out).isEqualTo("# comment\nHTCMS_FRONTEND_DATA_MODE=remote\nOTHER=1\nHTCMS_FRONTEND_DATA_API_BASE_URL=https://api.example.com\n");
    }

    @Test
    void startsAnEmptyFile() {
        assertThat(EnvFile.update("", Map.of("A", "1"))).isEqualTo("A=1\n");
    }
}
