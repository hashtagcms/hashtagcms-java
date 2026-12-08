package org.hashtagcms.admin.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** The admin's bean for {@link org.hashtagcms.core.install.LangDataCopier}, which moved to core for the installer. */
@Service
public class LangDataCopier extends org.hashtagcms.core.install.LangDataCopier {
    public LangDataCopier(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }
}
