package org.hashtagcms.core.install;

import org.hashtagcms.core.db.FlywayDefaultsEnvironmentPostProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code java -jar app.jar cms:install ...} in an app built on the modules. */
class CmsCommandParsingTest {

    @Test
    void recognisesTheInstallCommand() {
        assertTrue(CmsCommandEnvironmentPostProcessor.isInstallCommand("cms:install"));
        assertTrue(CmsCommandEnvironmentPostProcessor.isInstallCommand("foo, cms:install"));
        assertFalse(CmsCommandEnvironmentPostProcessor.isInstallCommand("cms:install-unlock"));
        assertFalse(CmsCommandEnvironmentPostProcessor.isInstallCommand(null));
    }

    @Test
    void turnsTheWebServerOffForTheCommand() {
        MockEnvironment env = new MockEnvironment().withProperty("nonOptionArgs", "cms:install");
        new CmsCommandEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertEquals("cms:install", env.getProperty(CmsCommandEnvironmentPostProcessor.COMMAND_PROPERTY));
        assertEquals("none", env.getProperty("spring.main.web-application-type"));

        MockEnvironment normal = new MockEnvironment();
        new CmsCommandEnvironmentPostProcessor().postProcessEnvironment(normal, null);
        assertNull(normal.getProperty(CmsCommandEnvironmentPostProcessor.COMMAND_PROPERTY));
    }

    @Test
    void parsesOptions() {
        Map<String, String> o = CmsInstallRunner.parse(new String[]{
                "cms:install", "--admin-email", "a@b.c", "--admin-password=s3cret pass", "--force",
                "--langs", "en,hi", "--schema-only"});
        assertEquals("a@b.c", o.get("admin-email"));
        assertEquals("s3cret pass", o.get("admin-password"));
        assertEquals("en,hi", o.get("langs"));
        assertTrue(o.containsKey("force") && o.containsKey("schema-only"));
    }

    @Test
    void springFlywayIsOffWhenTheAppHasNoScripts() {
        // The core module's test classpath has no db/migration scripts.
        assertFalse(FlywayDefaultsEnvironmentPostProcessor.hasAppMigrations(null));
        MockEnvironment env = new MockEnvironment();
        new FlywayDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, null);
        assertEquals("false", env.getProperty("spring.flyway.enabled"));

        MockEnvironment own = new MockEnvironment().withProperty("spring.flyway.enabled", "true");
        new FlywayDefaultsEnvironmentPostProcessor().postProcessEnvironment(own, null);
        assertEquals("true", own.getProperty("spring.flyway.enabled"));
    }
}
