package org.hashtagcms.app.cli;

import org.hashtagcms.core.db.SqliteDataSource;
import org.hashtagcms.core.event.HashtagCmsInstalledEvent;
import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** PHP HashtagCmsInstalled: add-ons hear about a finished install, and cms:packages-register tells them again. */
class CmsInstalledEventTest {

    @TempDir
    Path dir;

    private final List<Object> published = new ArrayList<>();

    private CmsInstallCommands commands(SqliteDataSource ds, ApplicationEventPublisher publisher) {
        CmsInstallCommands c = new CmsInstallCommands(ds, new ObjectMapper(), mock(UserRepository.class));
        ReflectionTestUtils.setField(c, "events", publisher);
        ReflectionTestUtils.setField(c, "bcryptRounds", 4);
        return c;
    }

    @Test
    void installThenPackagesRegisterPublishTheEventAfterTheSeed() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms.db"));
        // A listener sees the seeded data, which is why add-ons wait for this event.
        List<Long> sitesSeenByListener = new ArrayList<>();
        ApplicationEventPublisher publisher = event -> {
            published.add(event);
            sitesSeenByListener.add(new JdbcTemplate(ds).queryForObject("SELECT COUNT(*) FROM sites", Long.class));
        };
        CmsInstallCommands c = commands(ds, publisher);

        assertThat(c.packagesRegister()).contains("not installed yet");
        assertThat(published).isEmpty();

        String out = c.install("en", false, false, null, null, "Admin", null, null, null, null);
        assertThat(out).endsWith("Install complete.");
        assertThat(published).containsExactly(new HashtagCmsInstalledEvent(HashtagCmsInstalledEvent.CONSOLE));
        assertThat(sitesSeenByListener.getFirst()).isPositive();

        assertThat(c.packagesRegister()).contains("told to register");
        assertThat(published).last().isEqualTo(new HashtagCmsInstalledEvent(HashtagCmsInstalledEvent.PACKAGES_REGISTER));
    }

    @Test
    void aFailingListenerIsReported() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms2.db"));
        CmsInstallCommands c = commands(ds, event -> {
            throw new IllegalStateException("invoice tables missing");
        });

        String out = c.install("en", false, false, null, null, "Admin", null, null, null, null);
        assertThat(out).contains("An add-on failed to register its modules: invoice tables missing")
                .doesNotContain("Install complete.");
    }

    @Test
    void schemaOnlyDoesNotPublish() {
        SqliteDataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("cms3.db"));
        CmsInstallCommands c = commands(ds, published::add);
        c.install("en", true, false, null, null, "Admin", null, null, null, null);
        assertThat(published).isEmpty();
    }
}
