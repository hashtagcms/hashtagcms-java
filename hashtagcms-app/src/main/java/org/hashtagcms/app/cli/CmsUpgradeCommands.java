package org.hashtagcms.app.cli;

import org.flywaydb.core.Flyway;
import org.hashtagcms.core.db.CmsMigrations;
import org.flywaydb.core.api.MigrationInfo;
import org.hashtagcms.app.install.UpgradeSupport;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;

/**
 * {@code cms:upgrade} — upgrades a jar-based install from a GitHub release, following the
 * design in {@code docs/14-github-setup-and-upgrade.md}.
 *
 * <p>Because a running JVM cannot load the new jar's migrations, an upgrade is two steps:</p>
 * <ol>
 *   <li>{@code ./htcms cms:upgrade [--version v1.2.0]}: checks the release, backs up the
 *       current jar and {@code config/}, downloads the release jar and its {@code .sha256},
 *       verifies the checksum and places the jar next to the current one (the {@code htcms}
 *       and {@code cms} launchers pick the newest jar).</li>
 *   <li>{@code ./htcms cms:upgrade --migrate}: run with the new jar, applies its pending
 *       Flyway migrations and clears the caches. Then restart the service.</li>
 * </ol>
 * {@code --dry-run} only reports the target version and pending migrations. A git clone is
 * upgraded with {@code git pull} and a rebuild instead.
 */
@Component
public class CmsUpgradeCommands {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final ObjectProvider<CacheManager> cacheManager;

    @Value("${htcms.upgrade.repository:hashtagcms/hashtagcms-java}")
    private String repository;

    public CmsUpgradeCommands(DataSource dataSource, ObjectMapper objectMapper, ObjectProvider<CacheManager> cacheManager) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.cacheManager = cacheManager;
    }

    @Command(name = "cms:upgrade", description = "[#CMS]: Upgrade from a GitHub release (download, verify, back up), then --migrate", group = "HashtagCMS")
    public String upgrade(
            @Option(longName = "version", description = "Release tag to upgrade to, e.g. v1.2.0 (default: latest)") String version,
            @Option(longName = "dry-run", description = "Only show the target version and pending migrations", defaultValue = "false") boolean dryRun,
            @Option(longName = "migrate", description = "Apply pending Flyway migrations and clear caches (run with the new jar)", defaultValue = "false") boolean migrate) {
        StringBuilder out = new StringBuilder();
        if (migrate) {
            return migrate(out);
        }

        String current = UpgradeSupport.currentVersion();
        out.append("Current version: ").append(current != null ? current : "unknown").append('\n');

        UpgradeSupport.Release release;
        try {
            release = fetchRelease(version);
        } catch (Exception e) {
            return out + "Could not read the release from GitHub (" + repository + "): " + e.getMessage();
        }
        if (release.version() == null || release.version().isBlank()) {
            return out + "GitHub returned no release" + (version != null ? " for " + version : "") + ".";
        }
        out.append("Target version:  ").append(release.version()).append(" (").append(release.tag()).append(")\n");

        int cmp = current != null ? UpgradeSupport.compare(current, release.version()) : -1;
        if (cmp == 0 || (cmp > 0 && version == null)) {
            out.append(pendingMigrations());
            return out + "Already up to date.";
        }

        if (dryRun) {
            out.append(pendingMigrations());
            out.append(release.hasJar() ? "Release asset: " + release.jarName() + '\n'
                    : "This release has no hashtagcms-app jar with a .sha256 asset.\n");
            return out + "Dry run: nothing changed.";
        }

        Path currentJar = runningJar();
        if (currentJar == null) {
            return out + "Not running from a packaged jar. In a git clone, upgrade with:\n"
                    + "  git fetch --tags && git checkout " + release.tag() + "\n"
                    + "  mvn -DskipTests -pl hashtagcms-app -am package\n"
                    + "then run ./htcms cms:upgrade --migrate";
        }
        if (!release.hasJar()) {
            return out + "This release has no hashtagcms-app jar with a .sha256 asset; nothing downloaded.";
        }
        if (!UpgradeSupport.isTrustedDownload(release.jarUrl()) || !UpgradeSupport.isTrustedDownload(release.shaUrl())) {
            return out + "Refusing to download from a non-GitHub URL.";
        }

        Path installDir = currentJar.getParent();
        Path target = installDir.resolve(release.jarName());
        if (Files.exists(target)) {
            return out + release.jarName() + " is already present in " + installDir + ". Run ./htcms cms:upgrade --migrate.";
        }

        Path staging = null;
        try {
            // 1) Back up the current jar and config/ (the user's properties are never overwritten).
            Path backup = Path.of(".backups", LocalDateTime.now().format(STAMP));
            Files.createDirectories(backup);
            Files.copy(currentJar, backup.resolve(currentJar.getFileName()), StandardCopyOption.COPY_ATTRIBUTES);
            Path config = Path.of("config");
            if (Files.isDirectory(config)) copyTree(config, backup.resolve("config"));
            out.append("Backed up ").append(currentJar.getFileName()).append(Files.isDirectory(config) ? " and config/" : "")
               .append(" to ").append(backup.toAbsolutePath()).append('\n');

            // 2) Download + verify. Never place an unverified jar.
            staging = Files.createTempDirectory("htcms-upgrade-");
            Path jar = staging.resolve(release.jarName());
            download(release.jarUrl(), jar);
            String expected = UpgradeSupport.expectedDigest(downloadString(release.shaUrl()));
            String actual = UpgradeSupport.sha256(jar);
            if (expected == null || !expected.equals(actual)) {
                return out + "Checksum mismatch for " + release.jarName() + " (expected " + expected + ", got " + actual
                        + "). Nothing was installed.";
            }
            out.append("Downloaded and verified ").append(release.jarName()).append(" (sha256 ").append(actual).append(")\n");

            // 3) Install next to the current jar.
            Files.move(jar, target, StandardCopyOption.ATOMIC_MOVE);
            out.append("Installed ").append(target).append('\n');
        } catch (Exception e) {
            return out + "Upgrade failed: " + e.getMessage();
        } finally {
            deleteQuietly(staging);
        }

        return out + "Next: stop the app, then run ./htcms cms:upgrade --migrate (it uses the new jar), and start the app again.";
    }

    // ── steps ────────────────────────────────────────────────────────────────

    private String migrate(StringBuilder out) {
        try {
            var result = flyway().migrate();
            out.append("Schema: applied ").append(result.migrationsExecuted).append(" migration(s).\n");
        } catch (Exception e) {
            return out + "Migration failed: " + e.getMessage();
        }
        CacheManager cm = cacheManager.getIfAvailable();
        if (cm != null) {
            try {
                for (String name : cm.getCacheNames()) {
                    Cache c = cm.getCache(name);
                    if (c != null) c.clear();
                }
                out.append("Caches cleared.\n");
            } catch (Exception e) {
                out.append("WARNING: could not clear caches: ").append(e.getMessage()).append('\n');
            }
        }
        String v = UpgradeSupport.currentVersion();
        return out + "Upgrade complete" + (v != null ? " (version " + v + ")" : "") + ". Restart the service.";
    }

    private String pendingMigrations() {
        try {
            MigrationInfo[] pending = flyway().info().pending();
            StringBuilder sb = new StringBuilder("Pending migrations in this jar: ").append(pending.length).append('\n');
            for (MigrationInfo m : pending) {
                sb.append("  V").append(m.getVersion()).append(" ").append(m.getDescription()).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return "Could not read the migration status: " + e.getMessage() + '\n';
        }
    }

    private Flyway flyway() {
        return CmsMigrations.flyway(dataSource);
    }

    private UpgradeSupport.Release fetchRelease(String version) throws Exception {
        if (!repository.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) {
            throw new IllegalArgumentException("Invalid htcms.upgrade.repository: " + repository);
        }
        String path = (version == null || version.isBlank())
                ? "releases/latest"
                : "releases/tags/" + java.net.URLEncoder.encode(version.trim(), java.nio.charset.StandardCharsets.UTF_8);
        String json = downloadString("https://api.github.com/repos/" + repository + "/" + path);
        return UpgradeSupport.parseRelease(json, objectMapper);
    }

    private static HttpClient http() {
        return HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(20))
                .build();
    }

    private static HttpRequest get(String url) {
        return HttpRequest.newBuilder(URI.create(url))
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "hashtagcms-cli")
                .timeout(Duration.ofMinutes(5))
                .GET().build();
    }

    private static String downloadString(String url) throws Exception {
        HttpResponse<String> r = http().send(get(url), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode() + " from " + url);
        return r.body();
    }

    private static void download(String url, Path to) throws Exception {
        HttpResponse<Path> r = http().send(get(url), HttpResponse.BodyHandlers.ofFile(to));
        if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode() + " from " + url);
    }

    /** The jar this JVM was started from, or {@code null} when running from classes (IDE, mvn). */
    private static Path runningJar() {
        try {
            var src = CmsUpgradeCommands.class.getProtectionDomain().getCodeSource();
            String loc = src != null ? src.getLocation().toString() : "";
            // Boot fat jar: jar:nested:/path/app.jar/!BOOT-INF/classes/!/ or file:/path/app.jar
            String p = loc.replaceFirst("^jar:", "").replaceFirst("^nested:", "").replaceFirst("^file:", "");
            int idx = p.indexOf(".jar");
            if (idx < 0) return null;
            Path jar = Path.of(URI.create("file:" + p.substring(0, idx + 4)));
            return Files.isRegularFile(jar) ? jar : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static void copyTree(Path from, Path to) throws Exception {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path src : (Iterable<Path>) walk::iterator) {
                Path dst = to.resolve(from.relativize(src).toString());
                if (Files.isDirectory(src)) Files.createDirectories(dst);
                else Files.copy(src, dst, StandardCopyOption.COPY_ATTRIBUTES);
            }
        }
    }

    private static void deleteQuietly(Path dir) {
        if (dir == null) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (Exception ignored) {
            // temp dir; the OS cleans it eventually
        }
    }
}
