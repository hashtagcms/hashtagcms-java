package org.hashtagcms.core.session;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.session.web.http.CookieHttpSessionIdResolver;
import org.springframework.session.web.http.DefaultCookieSerializer;
import org.springframework.session.web.http.SessionRepositoryFilter;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

/**
 * Sessions in the database, the default like Laravel's: {@code htcms.session.store=database} (env
 * {@code HTCMS_SESSION_STORE}). Every server reads and writes the same {@code sessions} rows, so a visitor or an
 * admin stays signed in, and the admin's site, the language and form tokens hold, whichever server answers.
 *
 * <p>{@code htcms.session.store=memory} keeps sessions in each server's memory instead, and nothing here is created.
 * The idle timeout is {@code server.servlet.session.timeout} (default 30 minutes) and the cookie keeps the name
 * {@code server.servlet.session.cookie.name} (default {@code JSESSIONID}), as with in-memory sessions.</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(name = "htcms.session.store", havingValue = "database", matchIfMissing = true)
public class DatabaseSessionConfiguration {

    private static final Logger log = LoggerFactory.getLogger(DatabaseSessionConfiguration.class);

    /** How often each server deletes expired rows. */
    static final Duration CLEANUP_INTERVAL = Duration.ofMinutes(10);

    @Bean
    DatabaseSessionRepository htcmsDatabaseSessionRepository(DataSource dataSource, Environment env) {
        Duration timeout = Binder.get(env).bind("server.servlet.session.timeout", Duration.class)
                .orElse(Duration.ofMinutes(30));
        log.info("Sessions are kept in the database (sessions table), idle timeout {}.", timeout);
        return new DatabaseSessionRepository(new JdbcTemplate(dataSource), timeout,
                DatabaseSessionConfiguration.class.getClassLoader());
    }

    @Bean
    FilterRegistrationBean<SessionRepositoryFilter<DatabaseSession>> htcmsSessionRepositoryFilter(
            DatabaseSessionRepository repository, Environment env) {
        SessionRepositoryFilter<DatabaseSession> filter = new SessionRepositoryFilter<>(repository);
        DefaultCookieSerializer cookie = new DefaultCookieSerializer();
        Binder binder = Binder.get(env);
        cookie.setCookieName(binder.bind("server.servlet.session.cookie.name", String.class).orElse("JSESSIONID"));
        cookie.setUseBase64Encoding(false);
        cookie.setUseHttpOnlyCookie(!Boolean.FALSE.equals(
                binder.bind("server.servlet.session.cookie.http-only", Boolean.class).orElse(null)));
        binder.bind("server.servlet.session.cookie.secure", Boolean.class).ifBound(cookie::setUseSecureCookie);
        cookie.setSameSite(binder.bind("server.servlet.session.cookie.same-site", String.class).orElse("Lax"));
        binder.bind("server.servlet.session.cookie.domain", String.class).ifBound(cookie::setDomainName);
        binder.bind("server.servlet.session.cookie.path", String.class).ifBound(cookie::setCookiePath);
        CookieHttpSessionIdResolver resolver = new CookieHttpSessionIdResolver();
        resolver.setCookieSerializer(cookie);
        filter.setHttpSessionIdResolver(resolver);

        FilterRegistrationBean<SessionRepositoryFilter<DatabaseSession>> registration =
                new FilterRegistrationBean<>(filter);
        registration.setName("htcmsSessionRepositoryFilter");
        // Before Spring Security, so the security context is read from and saved to the database session.
        registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER);
        return registration;
    }

    @Bean
    FilterRegistrationBean<RequestInfo.Filter> htcmsSessionRequestInfoFilter() {
        FilterRegistrationBean<RequestInfo.Filter> registration = new FilterRegistrationBean<>(new RequestInfo.Filter());
        registration.setName("htcmsSessionRequestInfoFilter");
        registration.setOrder(SessionRepositoryFilter.DEFAULT_ORDER - 1);
        return registration;
    }

    @Bean
    ExpiredSessionCleanup htcmsExpiredSessionCleanup(DatabaseSessionRepository repository) {
        return new ExpiredSessionCleanup(repository);
    }

    /**
     * Deletes expired rows every {@link #CLEANUP_INTERVAL} (first run at a random point in the first interval, so
     * servers started together don't all clean at once). Deleting is idempotent, so several servers doing it is
     * harmless.
     */
    static final class ExpiredSessionCleanup implements DisposableBean {

        private final ScheduledExecutorService executor;

        ExpiredSessionCleanup(DatabaseSessionRepository repository) {
            executor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "htcms-session-cleanup");
                t.setDaemon(true);
                return t;
            });
            long every = CLEANUP_INTERVAL.toSeconds();
            executor.scheduleWithFixedDelay(() -> {
                try {
                    int removed = repository.deleteExpired(Instant.now());
                    if (removed > 0) {
                        log.debug("Deleted {} expired session(s).", removed);
                    }
                } catch (Exception e) {
                    log.warn("Could not delete expired sessions: {}", e.getMessage());
                }
            }, ThreadLocalRandom.current().nextLong(30, every), every, TimeUnit.SECONDS);
        }

        @Override
        public void destroy() {
            executor.shutdownNow();
        }
    }
}
