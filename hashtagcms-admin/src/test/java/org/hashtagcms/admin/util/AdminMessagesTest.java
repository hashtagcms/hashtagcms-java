package org.hashtagcms.admin.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;

/** The admin form messages come from validation.properties with the same English wording as before. */
class AdminMessagesTest {

    @AfterEach
    void reset() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void englishWordingIsUnchanged() {
        LocaleContextHolder.setLocale(Locale.US);
        assertThat(AdminMessages.get("admin.alias_taken.hook", "HEADER"))
                .isEqualTo("The alias \"HEADER\" is already in used.");
        assertThat(AdminMessages.get("admin.site_value_taken", "domain", "a.com"))
                .isEqualTo("The domain \"a.com\" is already used by another site.");
        assertThat(AdminMessages.get("admin.link_rewrite_format"))
                .isEqualTo("The link rewrite may only contain letters, digits and \"_\".");
        assertThat(AdminMessages.get("admin.module_property_taken", "x"))
                .isEqualTo("A property named \"x\" already exists for this module / site / platform / group combination.");
        assertThat(AdminMessages.get("admin.skeleton.modules_missing", "HEADER, FOOTER"))
                .isEqualTo("The following modules are not available for this site: HEADER, FOOTER");
        assertThat(AdminMessages.get("validation.integer", "site id"))
                .isEqualTo("The site id field must be an integer.");
        assertThat(AdminMessages.get("admin.select_platform")).isEqualTo("Please select a platform.");
    }

    @Test
    void aLanguageWithoutTheKeyFallsBackToEnglish() {
        LocaleContextHolder.setLocale(Locale.FRENCH);
        assertThat(AdminMessages.get("admin.choose_file")).isEqualTo("Please choose at least one file.");
    }
}
