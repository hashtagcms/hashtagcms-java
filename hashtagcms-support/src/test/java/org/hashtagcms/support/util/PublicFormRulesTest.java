package org.hashtagcms.support.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Public form values are stored as plain text, as PHP's CommonLogic::plainText() does. */
class PublicFormRulesTest {

    @Test
    void plainTextRemovesTagsAndScriptBlocks() {
        assertThat(PublicFormRules.plainText(" <b>Bold</b> name ")).isEqualTo("Bold name");
        assertThat(PublicFormRules.plainText("a<script>alert(1)</script>b")).isEqualTo("ab");
        assertThat(PublicFormRules.plainText("<svg><a xlink:href=\"javascript:x\">svg</a></svg>")).isEqualTo("svg");
        assertThat(PublicFormRules.plainText("cut <img src=x onerror=alert(1)")).isEqualTo("cut");
        assertThat(PublicFormRules.plainText("2 > 1 and fine")).isEqualTo("2 > 1 and fine");
        assertThat(PublicFormRules.plainText(null)).isNull();
    }
}
