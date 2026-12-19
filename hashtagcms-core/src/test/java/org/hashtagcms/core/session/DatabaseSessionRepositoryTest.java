package org.hashtagcms.core.session;

import org.hashtagcms.core.db.CmsMigrations;
import org.hashtagcms.core.db.SqliteDataSource;
import org.hashtagcms.support.security.CmsPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import javax.sql.DataSource;
import java.io.Serializable;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Sessions in PHP's {@code sessions} table (htcms.session.store=database), on SQLite with the real baseline.
 * Two repositories over one database stand for two servers.
 */
class DatabaseSessionRepositoryTest {

    @TempDir
    Path dir;

    private JdbcTemplate jdbc;
    private DatabaseSessionRepository serverA;
    private DatabaseSessionRepository serverB;

    @BeforeEach
    void setUp() {
        DataSource ds = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("sessions.db"));
        CmsMigrations.flyway(ds).migrate();
        jdbc = new JdbcTemplate(ds);
        serverA = new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30), getClass().getClassLoader());
        serverB = new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30), getClass().getClassLoader());
    }

    /** Runs {@code work} inside the request-info filter, as a real request does. */
    private void inRequest(Runnable work) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.7");
        request.addHeader("User-Agent", "TestBrowser/1.0");
        new RequestInfo.Filter().doFilter(request, new MockHttpServletResponse(),
                new MockFilterChain(new jakarta.servlet.http.HttpServlet() { }, (req, res, chain) -> work.run()));
    }

    private Map<String, Object> row(String id) {
        return jdbc.queryForMap("SELECT * FROM sessions WHERE id = ?", id);
    }

    private int rows() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM sessions", Integer.class);
    }

    @Test
    void aSessionSavedByOneServerIsReadByAnother() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute("admin_site_id", 3L);
        session.setAttribute("lang_id", 2L);
        SecurityContextImpl context = new SecurityContextImpl(new UsernamePasswordAuthenticationToken(
                new TestPrincipal(42L), null, List.of()));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
        inRequest(() -> serverA.save(session));

        assertEquals(DatabaseSession.ID_LENGTH, session.getId().length());
        Map<String, Object> row = row(session.getId());
        assertEquals(42L, ((Number) row.get("user_id")).longValue(), "user_id is the signed-in user, as in PHP");
        assertEquals("203.0.113.7", row.get("ip_address"));
        assertEquals("TestBrowser/1.0", row.get("user_agent"));
        assertEquals(session.getLastAccessedTime().getEpochSecond(), ((Number) row.get("last_activity")).longValue());

        DatabaseSession onB = serverB.findById(session.getId());
        assertNotNull(onB);
        assertEquals(3L, (Long) onB.getAttribute("admin_site_id"));
        assertEquals(2L, (Long) onB.getAttribute("lang_id"));
        SecurityContextImpl read = onB.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        assertEquals(42L, ((TestPrincipal) read.getAuthentication().getPrincipal()).getUserId());
        assertEquals(session.getCreationTime().toEpochMilli(), onB.getCreationTime().toEpochMilli());
        assertEquals(Duration.ofMinutes(30), onB.getMaxInactiveInterval());
    }

    @Test
    void anUnchangedSessionIsNotRewrittenAndLastActivityMovesOncePerMinute() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute("lang_id", 1L);
        inRequest(() -> serverA.save(session));
        long first = ((Number) row(session.getId()).get("last_activity")).longValue();

        DatabaseSession again = serverB.findById(session.getId());
        again.setLastAccessedTime(again.getLastAccessedTime().plusSeconds(30));
        jdbc.update("UPDATE sessions SET user_agent = 'marker' WHERE id = ?", session.getId());
        serverB.save(again);
        assertEquals(first, ((Number) row(session.getId()).get("last_activity")).longValue(), "30 s: not touched");
        assertEquals("marker", row(session.getId()).get("user_agent"), "nothing rewritten");

        again.setLastAccessedTime(Instant.ofEpochSecond(first).plusSeconds(61));
        serverB.save(again);
        assertEquals(first + 61, ((Number) row(session.getId()).get("last_activity")).longValue(), "61 s: touched");
        assertEquals("marker", row(session.getId()).get("user_agent"), "only last_activity moved");

        again.setAttribute("lang_id", 2L);
        serverB.save(again);
        assertEquals(2L, (Long) serverA.findById(session.getId()).getAttribute("lang_id"), "a change is written");
    }

    @Test
    void aChangedIdMovesTheRow() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute("k", "v");
        inRequest(() -> serverA.save(session));
        String oldId = session.getId();

        DatabaseSession loaded = serverB.findById(oldId);
        String newId = loaded.changeSessionId();
        serverB.save(loaded);

        assertNotEquals(oldId, newId);
        assertNull(serverA.findById(oldId), "the old id no longer signs anyone in");
        assertEquals("v", serverA.findById(newId).getAttribute("k"));
        assertEquals(1, rows());
    }

    @Test
    void expiredSessionsAreNotReturnedAndAreDeleted() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute("k", "v");
        inRequest(() -> serverA.save(session));
        jdbc.update("UPDATE sessions SET last_activity = ? WHERE id = ?",
                Instant.now().minus(Duration.ofMinutes(31)).getEpochSecond(), session.getId());

        assertNull(serverB.findById(session.getId()));
        assertEquals(0, rows());
    }

    @Test
    void cleanupDeletesOnlyExpiredRows() throws Exception {
        DatabaseSession live = serverA.createSession();
        DatabaseSession old = serverA.createSession();
        inRequest(() -> {
            serverA.save(live);
            serverA.save(old);
        });
        jdbc.update("UPDATE sessions SET last_activity = ? WHERE id = ?",
                Instant.now().minus(Duration.ofHours(2)).getEpochSecond(), old.getId());

        assertEquals(1, serverB.deleteExpired(Instant.now()));
        assertNotNull(serverA.findById(live.getId()));
    }

    private DatabaseSession signedIn(long userId) throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                new UsernamePasswordAuthenticationToken(new TestPrincipal(userId), null, List.of())));
        inRequest(() -> serverA.save(session));
        return session;
    }

    @Test
    void logoutOtherDevicesDeletesOnlyThatUsersOtherSessions() throws Exception {
        DatabaseSession mine = signedIn(42L);
        DatabaseSession myPhone = signedIn(42L);
        DatabaseSession myLaptop = signedIn(42L);
        DatabaseSession someoneElse = signedIn(7L);
        DatabaseSession guest = serverA.createSession();
        guest.setAttribute("lang_id", 1L);
        inRequest(() -> serverA.save(guest));

        assertEquals(2, serverB.deleteOtherSessionsOf(42L, mine.getId()));
        assertNotNull(serverB.findById(mine.getId()), "the browser that asked stays signed in");
        assertNull(serverA.findById(myPhone.getId()));
        assertNull(serverA.findById(myLaptop.getId()));
        assertNotNull(serverA.findById(someoneElse.getId()));
        assertNotNull(serverA.findById(guest.getId()));
        assertEquals(0, serverA.deleteOtherSessionsOf(null, mine.getId()));
    }

    @Test
    void deleteEndsTheSessionOnEveryServer() throws Exception {
        DatabaseSession session = serverA.createSession();
        inRequest(() -> serverA.save(session));
        serverB.deleteById(session.getId());
        assertNull(serverA.findById(session.getId()));
    }

    @Test
    void anAttributeThatCantBeSerialisedIsLeftOutAndTheRestIsSaved() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setAttribute("ok", new ArrayList<>(List.of("a", "b")));
        session.setAttribute("bad", new Object());
        inRequest(() -> serverA.save(session));

        DatabaseSession read = serverB.findById(session.getId());
        assertEquals(List.of("a", "b"), read.getAttribute("ok"));
        assertFalse(read.getAttributeNames().contains("bad"));
    }

    @Test
    void anUnreadablePayloadStartsAFreshSession() {
        jdbc.update("INSERT INTO sessions (id, user_id, ip_address, user_agent, payload, last_activity)"
                + " VALUES ('php-session', NULL, NULL, NULL, 'YToxOntzOjM6ImZvbyI7czozOiJiYXIiO30=', ?)",
                Instant.now().getEpochSecond());
        assertNull(serverA.findById("php-session"));
        assertEquals(0, rows());
    }

    @Test
    void unknownAndOddIdsFindNothing() {
        assertNull(serverA.findById("no-such-session"));
        assertNull(serverA.findById(""));
        assertNull(serverA.findById("x".repeat(300)));
    }

    @Test
    void aSavedSessionKeepsItsOwnTimeout() throws Exception {
        DatabaseSession session = serverA.createSession();
        session.setMaxInactiveInterval(Duration.ofMinutes(5));
        inRequest(() -> serverA.save(session));
        DatabaseSession read = serverB.findById(session.getId());
        assertEquals(Duration.ofMinutes(5), read.getMaxInactiveInterval());
        assertTrue(read.isExpired(Instant.now().plus(Duration.ofMinutes(6))));
        assertFalse(read.isExpired(Instant.now().plus(Duration.ofMinutes(4))));
    }

    private record TestPrincipal(Long id) implements CmsPrincipal, Serializable {
        @Override
        public Long getUserId() {
            return id;
        }

        @Override
        public String getDisplayName() {
            return "Test";
        }

        @Override
        public boolean isStaff() {
            return true;
        }
    }

    @Test
    void beforeInstallSessionsStayInMemoryAndMoveIntoTheTableOnceItExists() throws Exception {
        DataSource fresh = new SqliteDataSource("jdbc:sqlite:" + dir.resolve("fresh.db"));
        JdbcTemplate freshJdbc = new JdbcTemplate(fresh);
        DatabaseSessionRepository server = new DatabaseSessionRepository(freshJdbc, Duration.ofMinutes(30),
                getClass().getClassLoader());

        // No sessions table yet (the web installer is running): the session lives in this server's memory.
        DatabaseSession session = server.createSession();
        session.setAttribute("install_step", 2);
        inRequest(() -> server.save(session));
        assertEquals(2, server.findById(session.getId()).<Integer>getAttribute("install_step"));

        // The installer migrates; the next save (after the re-check interval) writes the row.
        CmsMigrations.flyway(fresh).migrate();
        Thread.sleep(DatabaseSessionRepository.TABLE_RECHECK.toMillis() + 200);
        session.setAttribute("install_step", 3);
        inRequest(() -> server.save(session));
        assertEquals(1, (int) freshJdbc.queryForObject("SELECT COUNT(*) FROM sessions WHERE id = ?", Integer.class,
                session.getId()));

        DatabaseSessionRepository other = new DatabaseSessionRepository(freshJdbc, Duration.ofMinutes(30),
                getClass().getClassLoader());
        assertEquals(3, other.findById(session.getId()).<Integer>getAttribute("install_step"),
                "another server reads it from the table");
    }

    /** htcms.session.table: an app that may not write PHP's sessions table keeps its sessions in a table of its own. */
    @Test
    void sessionsCanLiveInAnotherTable() throws Exception {
        jdbc.execute("CREATE TABLE site_sessions (id varchar(255) PRIMARY KEY, user_id integer, ip_address varchar(45),"
                + " user_agent text, payload text NOT NULL, last_activity integer NOT NULL)");
        DatabaseSessionRepository site = new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30),
                getClass().getClassLoader(), "site_sessions");
        DatabaseSessionRepository otherServer = new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30),
                getClass().getClassLoader(), "site_sessions");

        DatabaseSession session = site.createSession();
        session.setAttribute("cart", "two tickets");
        inRequest(() -> site.save(session));
        assertEquals("two tickets", otherServer.findById(session.getId()).<String>getAttribute("cart"));
        assertEquals(1, (int) jdbc.queryForObject("SELECT COUNT(*) FROM site_sessions", Integer.class));
        assertEquals(0, rows(), "nothing goes to PHP's sessions table");

        // Touch, id change, expiry and delete all use the same table.
        String oldId = session.getId();
        session.changeSessionId();
        inRequest(() -> site.save(session));
        assertNull(otherServer.findById(oldId));
        assertNotNull(otherServer.findById(session.getId()));
        assertEquals(0, site.deleteExpired(Instant.now()));
        assertEquals(1, site.deleteExpired(Instant.now().plus(Duration.ofHours(1))));
        assertEquals(0, (int) jdbc.queryForObject("SELECT COUNT(*) FROM site_sessions", Integer.class));
    }

    @Test
    void aTableNameMustBeAPlainIdentifier() {
        for (String bad : List.of("", " ", "sessions; DROP TABLE users", "site-sessions", "1sessions", "a.b", "\"s\"")) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30), getClass().getClassLoader(), bad),
                    bad);
        }
        assertEquals("Site_Sessions2", new DatabaseSessionRepository(jdbc, Duration.ofMinutes(30),
                getClass().getClassLoader(), "Site_Sessions2").table());
    }
}
