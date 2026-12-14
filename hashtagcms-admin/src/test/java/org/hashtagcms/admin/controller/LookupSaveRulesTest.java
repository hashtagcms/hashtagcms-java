package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Platform link rewrite format ported from PHP (uniqueness is a Rule.unique in the save rules, see RuleUniqueTest). */
class LookupSaveRulesTest {

    @Test
    void platformLinkRewriteIsWordCharacters() {
        assertThat(PlatformController.LINK_REWRITE.matcher("web_app2").matches()).isTrue();
        assertThat(PlatformController.LINK_REWRITE.matcher("web-app").matches()).isFalse();
        assertThat(PlatformController.LINK_REWRITE.matcher("").matches()).isFalse();
    }
}
