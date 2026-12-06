package org.hashtagcms.app.install;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;

/**
 * The browser that opens {@code /install} first owns the install until it finishes (PHP's
 * {@code HashtagCms\Core\Installer\InstallClaim}).
 *
 * <p>The first visit to {@code /install} on a site that is not installed gets a random claim token in a cookie; the
 * server keeps only its SHA-256 hash, with the time it was last used, in a small file (the database tables may not
 * exist yet). Every installer step must carry that cookie, so someone who opens {@code /install} later cannot finish
 * first. A claim nobody uses for {@code htcms.installer.claim-minutes} (30 by default) lapses and the next visitor
 * gets it; {@code ./htcms cms:install-unlock} removes it at once.</p>
 *
 * <p>The file is {@code htcms.installer.claim-file} when set, else one in the system temp folder named after the
 * database URL, so the web app and the command line find the same file.</p>
 */
public final class InstallClaim {

    public static final String COOKIE = "htcms_install_claim";

    public static final String IN_PROGRESS = "An installation is already in progress in another browser. "
            + "Finish it there, wait until it has been idle for a while, or run \"./htcms cms:install-unlock\" on the server.";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Path file;
    private final Duration idle;
    private final Clock clock;

    public InstallClaim(Path file, Duration idle, Clock clock) {
        this.file = file;
        this.idle = idle.isNegative() || idle.isZero() ? Duration.ofMinutes(1) : idle;
        this.clock = clock;
    }

    /** The claim for a database: {@code configuredFile} when given, else a temp file named after the URL. */
    public static InstallClaim forDatabase(String datasourceUrl, String configuredFile, long idleMinutes) {
        Path path = configuredFile != null && !configuredFile.isBlank()
                ? Path.of(configuredFile.trim())
                : Path.of(System.getProperty("java.io.tmpdir"),
                        "hashtagcms-install-" + sha256(datasourceUrl == null ? "" : datasourceUrl).substring(0, 16) + ".claim");
        return new InstallClaim(path, Duration.ofMinutes(Math.max(1, idleMinutes)), Clock.systemUTC());
    }

    public Path file() {
        return file;
    }

    public Duration idle() {
        return idle;
    }

    /** Whether {@code token} is the live claim. A matching token refreshes the claim's time. */
    public synchronized boolean owns(String token) {
        if (token == null || token.isBlank() || !Files.exists(file)) {
            return false;
        }
        String hash = sha256(token);
        return locked(stored -> {
            if (stored == null || expired(stored) || !MessageDigest.isEqual(
                    stored.hash().getBytes(StandardCharsets.UTF_8), hash.getBytes(StandardCharsets.UTF_8))) {
                return new Step<>(false, stored);
            }
            return new Step<>(true, new Stored(stored.hash(), clock.millis()));
        });
    }

    /** Gives the caller the claim when nobody holds a live one: the new token, or empty when another browser has it. */
    public synchronized Optional<String> take() {
        return locked(stored -> {
            if (stored != null && !expired(stored)) {
                return new Step<>(Optional.<String>empty(), stored);
            }
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String token = HexFormat.of().formatHex(bytes);
            return new Step<>(Optional.of(token), new Stored(sha256(token), clock.millis()));
        });
    }

    /** Removes the claim (after the install, or from {@code cms:install-unlock}). True when there was one. */
    public synchronized boolean release() {
        try {
            return Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot remove the install claim file " + file + ": " + e.getMessage(), e);
        }
    }

    private boolean expired(Stored stored) {
        return stored.at() < clock.millis() - idle.toMillis();
    }

    private record Stored(String hash, long at) {
        static Stored parse(String text) {
            String[] parts = text == null ? new String[0] : text.trim().split(" ");
            if (parts.length != 2 || parts[0].length() != 64) return null;
            try {
                return new Stored(parts[0], Long.parseLong(parts[1]));
            } catch (NumberFormatException e) {
                return null;
            }
        }

        String format() {
            return hash + " " + at;
        }
    }

    private record Step<T>(T result, Stored store) {
    }

    private interface Work<T> {
        Step<T> run(Stored stored);
    }

    /** Runs {@code work} on the stored claim under an exclusive file lock, so two servers cannot both take it. */
    private <T> T locked(Work<T> work) {
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ,
                    StandardOpenOption.WRITE);
                 FileLock ignored = channel.lock()) {
                ByteBuffer buffer = ByteBuffer.allocate((int) Math.min(channel.size(), 1024));
                channel.read(buffer, 0);
                Stored stored = Stored.parse(new String(buffer.array(), 0, buffer.position(), StandardCharsets.UTF_8));
                Step<T> step = work.run(stored);
                if (step.store() != null && !step.store().equals(stored)) {
                    channel.truncate(0);
                    channel.write(ByteBuffer.wrap(step.store().format().getBytes(StandardCharsets.UTF_8)), 0);
                    channel.force(false);
                }
                return step.result();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot use the install claim file " + file + ": " + e.getMessage(), e);
        }
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
