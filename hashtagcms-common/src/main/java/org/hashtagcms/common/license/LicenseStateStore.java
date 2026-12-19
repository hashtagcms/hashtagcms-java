package org.hashtagcms.common.license;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Properties;
import java.util.TreeMap;

/**
 * Persists a small, integrity-checked license state to disk so that:
 * <ul>
 *   <li>the trial clock cannot be reset simply by restarting the JVM;</li>
 *   <li>a last-good validation timestamp survives a license-server outage.</li>
 * </ul>
 *
 * <p>The file carries a SHA-256 checksum over its contents; if it is tampered
 * with (or missing) the state is treated as fresh. This is deterrence, not
 * strong cryptography — the authoritative gate remains the signed JWT.</p>
 */
final class LicenseStateStore {

    private static final String SALT = "hashtagcms.license.state.v1";
    private static final String KEY_TRIAL_START = "trial.start.";
    private static final String SIG = "sig";

    private final Path file;
    private final Properties props = new Properties();

    LicenseStateStore(String cacheDir) {
        String resolved = cacheDir.replace("${user.home}", System.getProperty("user.home", "."));
        this.file = Path.of(resolved, "license.state");
        load();
    }

    private void load() {
        try {
            if (!Files.exists(file)) {
                return;
            }
            String content = Files.readString(file, StandardCharsets.UTF_8);
            Properties loaded = new Properties();
            loaded.load(new java.io.StringReader(content));
            String stored = loaded.getProperty(SIG, "");
            loaded.remove(SIG);
            if (stored.equals(checksum(loaded))) {
                props.putAll(loaded);
            }
            // else: tampered/corrupt -> ignore, behave as fresh state
        } catch (Exception ignored) {
            // Unreadable state -> behave as fresh.
        }
    }

    /**
     * Trial start (epoch seconds) for one licensed add-on, set to now and saved the first
     * time that module asks. Each module gets its own trial, so a module added later
     * still gets its full trial.
     */
    long trialStartOrInit(String slug) {
        String v = props.getProperty(KEY_TRIAL_START + slug);
        if (v != null) {
            try {
                return Long.parseLong(v);
            } catch (NumberFormatException ignored) {
                // fall through to re-init
            }
        }
        long now = System.currentTimeMillis() / 1000L;
        props.setProperty(KEY_TRIAL_START + slug, Long.toString(now));
        save();
        return now;
    }

    void recordGood(String slug) {
        props.setProperty("good." + slug, Long.toString(System.currentTimeMillis() / 1000L));
        save();
    }

    Long lastGood(String slug) {
        String v = props.getProperty("good." + slug);
        try {
            return v == null ? null : Long.parseLong(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void save() {
        try {
            // file is always <cacheDir>/license.state, so it has a parent.
            Files.createDirectories(java.util.Objects.requireNonNull(file.getParent()));
            Properties out = new Properties();
            out.putAll(props);
            out.setProperty(SIG, checksum(props));
            StringBuilder sb = new StringBuilder("# HashtagCMS license state — do not edit\n");
            // deterministic ordering for a stable checksum on reload
            new TreeMap<>((java.util.Map) out).forEach((k, v) -> sb.append(k).append('=').append(v).append('\n'));
            Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // Non-fatal: we simply lose cross-restart persistence this run.
        }
    }

    private static String checksum(Properties p) {
        try {
            StringBuilder sb = new StringBuilder(SALT);
            new TreeMap<>((java.util.Map) p).forEach((k, v) -> sb.append('|').append(k).append('=').append(v));
            byte[] d = MessageDigest.getInstance("SHA-256").digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : d) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
