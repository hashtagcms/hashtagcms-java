package org.hashtagcms.api.helpers;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Visitor-supplied values are encoded when placed into a module's service URL. */
class ModuleLoaderHelperUrlTest {

    @Test
    void valuesAreEncodedSoTheyCantChangeTheUrlShape() {
        String url = ModuleLoaderHelper.substituteUrlParam("https://svc.internal/items/:id?lang=:lang", "id",
                "1/../../admin?token=x#");
        assertThat(url).isEqualTo("https://svc.internal/items/1%2F..%2F..%2Fadmin%3Ftoken%3Dx%23?lang=:lang");
    }

    @Test
    void keyMatchesWholeNamesOnlyAndSpecialCharactersAreLiteral() {
        assertThat(ModuleLoaderHelper.substituteUrlParam("/a/:id/:idx", "id", "7")).isEqualTo("/a/7/:idx");
        assertThat(ModuleLoaderHelper.substituteUrlParam("/p/:q", "q", "a b$1\\")).isEqualTo("/p/a%20b%241%5C");
        assertThat(ModuleLoaderHelper.substituteUrlParam("http://host:8080/:id", "id", 3)).isEqualTo("http://host:8080/3");
    }
}
