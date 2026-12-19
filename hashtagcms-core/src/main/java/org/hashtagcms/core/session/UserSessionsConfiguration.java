package org.hashtagcms.core.session;

import org.hashtagcms.support.security.CmsRememberMeServices;
import org.hashtagcms.support.security.CmsUserDetailsService;
import org.hashtagcms.support.security.RememberMeKey;
import org.hashtagcms.support.security.RememberMeStamp;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;

import javax.sql.DataSource;
import java.util.List;

/** "Log out other devices": {@link UserSessions}, the remember-me stamp and, with memory sessions, the tracker. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class UserSessionsConfiguration {

    /** {@code users.remember_token}, mixed into the remember-me signature; a new value ends the user's cookies. */
    @Bean
    @ConditionalOnMissingBean(RememberMeStamp.class)
    RememberMeStamp htcmsRememberMeStamp(DataSource dataSource) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        return username -> {
            try {
                List<String> tokens = jdbc.queryForList(
                        "SELECT remember_token FROM users WHERE email = ? AND deleted_at IS NULL", String.class, username);
                return tokens.isEmpty() ? null : tokens.get(0);
            } catch (org.springframework.dao.DataAccessException e) {
                return null; // before install: no users table yet
            }
        };
    }

    @Bean
    @ConditionalOnProperty(name = "htcms.session.store", havingValue = "memory")
    MemorySessionTracker htcmsMemorySessionTracker() {
        return new MemorySessionTracker();
    }

    @Bean
    UserSessions htcmsUserSessions(DataSource dataSource,
                                   ObjectProvider<DatabaseSessionRepository> databaseSessions,
                                   ObjectProvider<MemorySessionTracker> memorySessions,
                                   ObjectProvider<UserDetailsService> users,
                                   ObjectProvider<RememberMeStamp> stamp,
                                   @Value("${htcms.security.remember-me-key:${REMEMBER_ME_KEY:}}") String rememberMeKey) {
        // The library's own store first: an app with a sign-in of its own has a second UserDetailsService.
        UserDetailsService uds = CmsUserDetailsService.pick(users);
        CmsRememberMeServices rememberMe = uds == null ? null
                : new CmsRememberMeServices(RememberMeKey.resolve(rememberMeKey), uds, stamp.getIfAvailable());
        return new UserSessions(new JdbcTemplate(dataSource), databaseSessions.getIfAvailable(),
                memorySessions.getIfAvailable(), rememberMe);
    }
}
