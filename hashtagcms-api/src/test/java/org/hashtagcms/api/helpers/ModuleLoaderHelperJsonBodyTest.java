package org.hashtagcms.api.helpers;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP Http::...->json(): a service module's JSON answer reaches the view as lists and maps, not text. */
class ModuleLoaderHelperJsonBodyTest {

    private final ModuleLoaderHelper helper = new ModuleLoaderHelper();

    @Test
    void jsonArrayBecomesListOfMaps() {
        Object data = helper.decodeServiceBody("[{\"author\":\"A\",\"download_url\":\"https://x/1.jpg\"}]");
        assertThat(data).isInstanceOf(List.class);
        assertThat(((Map<?, ?>) ((List<?>) data).getFirst()).get("download_url")).isEqualTo("https://x/1.jpg");
    }

    @Test
    void jsonObjectBecomesMap() {
        assertThat(helper.decodeServiceBody(" {\"a\":1} ")).isEqualTo(Map.of("a", 1));
    }

    @Test
    void nonJsonStaysText() {
        assertThat(helper.decodeServiceBody("hello")).isEqualTo("hello");
        assertThat(helper.decodeServiceBody("{broken")).isEqualTo("{broken");
    }
}
