package org.hashtagcms.support.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** htcms.session.store: database (default) or memory; anything else, or database set without a database, stops startup. */
class SessionStoreCheckTest {

    @Test
    void memoryAndDatabaseAreAccepted() {
        assertDoesNotThrow(() -> SessionStoreCheck.check(null, true));
        // Left out in a website without a database (api mode): sessions stay in memory, no error.
        assertDoesNotThrow(() -> SessionStoreCheck.check(null, false));
        assertDoesNotThrow(() -> SessionStoreCheck.check("memory", false));
        assertDoesNotThrow(() -> SessionStoreCheck.check("database", true));
        assertDoesNotThrow(() -> SessionStoreCheck.check("DATABASE", true));
    }

    @Test
    void databaseWithoutTheDatabaseModuleStopsStartup() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> SessionStoreCheck.check("database", false));
        assertTrue(e.getMessage().contains("sticky sessions"));
    }

    @Test
    void anUnknownStoreStopsStartup() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> SessionStoreCheck.check("redis", true));
        assertTrue(e.getMessage().contains("'database' (default) or 'memory'"));
    }
}
