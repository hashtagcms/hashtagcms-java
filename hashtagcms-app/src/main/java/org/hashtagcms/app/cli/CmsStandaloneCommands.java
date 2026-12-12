package org.hashtagcms.app.cli;

import org.hashtagcms.app.install.PropertiesFile;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Environment set-up commands that the PHP edition ships as artisan commands:
 * {@code cms:setup-standalone} and {@code cms:test-adminpanel}.
 */
@Component
public class CmsStandaloneCommands {

    /**
     * PHP: {@code cms:setup-standalone}. Points this install's frontend at a remote
     * HashtagCMS API (frontend-only deployment) by writing the
     * {@code htcms.frontend.data.*} keys into {@code config/application.properties}, which the
     * app reads at start-up. Views and assets ship inside the jars, so unlike PHP nothing is published:
     * override a template by putting a file with the same path on the classpath.
     */
    @Command(name = "cms:setup-standalone", description = "[#CMS]: Configure a standalone frontend that reads from a remote HashtagCMS API", group = "HashtagCMS")
    public String setupStandalone(
            @Option(longName = "api-url", description = "Base URL of the HashtagCMS API including its prefix, e.g. https://admin.example.com/hashtag-cms/api/hashtagcms") String apiUrl,
            @Option(longName = "internal-key", description = "Shared secret matching the API's htcms.api.internal-key (optional)") String internalKey,
            @Option(longName = "config-file", description = "The properties file to update (default: config/application.properties)") String configFile,
            @Option(longName = "force", description = "Overwrite keys that are already set", defaultValue = "false") boolean force) {
        if (apiUrl == null || apiUrl.isBlank()) {
            return "Please pass --api-url, e.g. ./htcms cms:setup-standalone --api-url https://admin.example.com/hashtag-cms/api/hashtagcms";
        }
        String url = apiUrl.trim().replaceAll("/+$", "");
        if (!url.matches("https?://\\S+")) {
            return "--api-url must start with http:// or https://";
        }
        Path env = configFile == null || configFile.isBlank() ? PropertiesFile.defaultFile() : Path.of(configFile);
        Map<String, String> values = new LinkedHashMap<>();
        values.put("htcms.frontend.data.mode", "api");
        values.put("htcms.frontend.data.api-base-url", url);
        if (internalKey != null && !internalKey.isBlank()) {
            values.put("htcms.api.internal-key", internalKey.trim());
        }
        try {
            if (Files.exists(env) && !force) {
                String content = Files.readString(env);
                List<String> already = new ArrayList<>();
                for (String key : values.keySet()) {
                    if (PropertiesFile.contains(content, key)) already.add(key);
                }
                if (!already.isEmpty()) {
                    return env + " already sets " + String.join(", ", already) + ". Re-run with --force to overwrite.";
                }
            }
            PropertiesFile.update(env, values);
        } catch (Exception e) {
            return "Could not update " + env + ": " + e.getMessage();
        }
        return "Updated " + env.toAbsolutePath() + ":\n"
                + "  htcms.frontend.data.mode=api\n"
                + "  htcms.frontend.data.api-base-url=" + url + "\n"
                + (values.containsKey("htcms.api.internal-key") ? "  htcms.api.internal-key=(set)\n" : "")
                + "Restart with ./htcms restart. Make sure the API has a site whose domain matches this frontend.";
    }

    /**
     * PHP: {@code cms:test-adminpanel}. Runs the admin panel's test suite with Maven. Needs
     * a source checkout (a {@code pom.xml} in the current folder) and Maven on the PATH.
     */
    @Command(name = "cms:test-adminpanel", description = "[#CMS]: Run the admin panel test suite (source checkout + Maven)", group = "HashtagCMS")
    public String testAdminPanel(
            @Option(longName = "filter", description = "Only run matching tests (Surefire -Dtest pattern)") String filter,
            @Option(longName = "group", description = "Only run tests tagged with this JUnit tag (PHP --group)") String group) {
        if (!Files.isRegularFile(Path.of("pom.xml")) || !Files.isDirectory(Path.of("hashtagcms-admin"))) {
            return "Run this from the root of a HashtagCMS source checkout (pom.xml and hashtagcms-admin/ not found).";
        }
        if (filter != null && !filter.isBlank() && !filter.matches("[A-Za-z0-9_*#.,+-]+")) {
            return "Invalid --filter.";
        }
        if (group != null && !group.isBlank() && !group.matches("[A-Za-z0-9_.,!&|()-]+")) {
            return "Invalid --group.";
        }
        List<String> cmd = new ArrayList<>(List.of(maven(), "-B", "-pl", "hashtagcms-admin", "-am", "test",
                "-Dsurefire.failIfNoSpecifiedTests=false"));
        if (filter != null && !filter.isBlank()) cmd.add("-Dtest=" + filter);
        if (group != null && !group.isBlank()) cmd.add("-Dgroups=" + group);
        try {
            Process p = new ProcessBuilder(cmd).inheritIO().start();
            if (!p.waitFor(60, TimeUnit.MINUTES)) {
                p.destroyForcibly();
                return "Admin panel tests timed out after 60 minutes.";
            }
            return p.exitValue() == 0 ? "Admin panel tests passed." : "Admin panel tests failed (exit " + p.exitValue() + ").";
        } catch (Exception e) {
            return "Could not run Maven (" + String.join(" ", cmd) + "): " + e.getMessage();
        }
    }

    private static String maven() {
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        File wrapper = new File(windows ? "mvnw.cmd" : "mvnw");
        if (wrapper.isFile() && wrapper.canExecute()) return wrapper.getAbsolutePath();
        return windows ? "mvn.cmd" : "mvn";
    }
}
