package org.hashtagcms.core.session;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import javax.sql.DataSource;
import org.hashtagcms.core.db.SqliteDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.core.userdetails.UserDetailsService;

/** An app with a sign-in of its own has a second UserDetailsService next to the library's: startup must not fail on it. */
class UserSessionsConfigurationTest {

    @TempDir
    Path dir;

    private WebApplicationContextRunner runner() {
        DataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("db.sqlite"));
        return new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(UserSessionsConfiguration.class))
                .withPropertyValues("htcms.session.store=memory")
                .withBean(DataSource.class, () -> ds);
    }

    @Test
    void oneUserDetailsServiceIsUsedForRememberMe() {
        runner().withBean("users", UserDetailsService.class, () -> name -> null)
                .run(ctx -> assertThat(ctx).hasNotFailed().hasSingleBean(UserSessions.class));
    }

    @Test
    void twoUserDetailsServicesDoNotStopStartup() {
        runner().withBean("libraryUsers", UserDetailsService.class, () -> name -> null)
                .withBean("appUsers", UserDetailsService.class, () -> name -> null)
                .run(ctx -> assertThat(ctx).hasNotFailed().hasSingleBean(UserSessions.class));
    }
}
