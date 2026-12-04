package org.hashtagcms.app.install;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Properties;

/**
 * Pure helpers behind {@code cms:upgrade} (kept free of I/O side effects where possible so
 * they can be unit tested): version comparison, GitHub release parsing, SHA-256 checks.
 */
public final class UpgradeSupport {

    private UpgradeSupport() { }

    /** A GitHub release reduced to what the upgrade needs. */
    public record Release(String tag, String version, String jarName, String jarUrl, String shaUrl) {
        public boolean hasJar() {
            return jarUrl != null && shaUrl != null;
        }
    }

    /** {@code v1.2.0} → {@code 1.2.0}. */
    public static String normalize(String version) {
        if (version == null) return "";
        String v = version.trim();
        return v.startsWith("v") || v.startsWith("V") ? v.substring(1) : v;
    }

    /**
     * Compares dotted versions numerically ({@code 1.10.0 > 1.9.3}); a pre-release suffix
     * ({@code 1.0.0-RC1}) sorts before the release itself.
     */
    public static int compare(String a, String b) {
        String[] pa = normalize(a).split("-", 2);
        String[] pb = normalize(b).split("-", 2);
        String[] na = pa[0].split("\\.");
        String[] nb = pb[0].split("\\.");
        for (int i = 0; i < Math.max(na.length, nb.length); i++) {
            int x = i < na.length ? parseInt(na[i]) : 0;
            int y = i < nb.length ? parseInt(nb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        boolean preA = pa.length > 1, preB = pb.length > 1;
        if (preA != preB) return preA ? -1 : 1;
        return preA ? pa[1].compareTo(pb[1]) : 0;
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D.*$", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Reads a GitHub Releases API object. The app jar is the {@code hashtagcms-app-*.jar}
     * asset (not -sources/-javadoc), and its checksum the asset named {@code <jar>.sha256}.
     */
    public static Release parseRelease(String json, ObjectMapper mapper) {
        JsonNode root = mapper.readTree(json);
        String tag = text(root.get("tag_name"));
        String jarName = null, jarUrl = null, shaUrl = null;
        JsonNode assets = root.get("assets");
        if (assets != null && assets.isArray()) {
            for (JsonNode a : assets) {
                String name = text(a.get("name"));
                if (name != null && name.startsWith("hashtagcms-app-") && name.endsWith(".jar")
                        && !name.contains("-sources") && !name.contains("-javadoc")) {
                    jarName = name;
                    jarUrl = text(a.get("browser_download_url"));
                }
            }
            if (jarName != null) {
                for (JsonNode a : assets) {
                    if ((jarName + ".sha256").equals(text(a.get("name")))) {
                        shaUrl = text(a.get("browser_download_url"));
                    }
                }
            }
        }
        return new Release(tag, normalize(tag), jarName, jarUrl, shaUrl);
    }

    private static String text(JsonNode n) {
        return n == null || n.isNull() ? null : n.asText();
    }

    /** Only HTTPS downloads from GitHub's own hosts are accepted. */
    public static boolean isTrustedDownload(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.ROOT);
        return u.startsWith("https://github.com/") || u.startsWith("https://objects.githubusercontent.com/")
                || u.startsWith("https://api.github.com/");
    }

    /** The hex digest from a {@code .sha256} file ({@code <hex>} or {@code <hex>  <file>}). */
    public static String expectedDigest(String shaFileContent) {
        if (shaFileContent == null) return null;
        String first = shaFileContent.trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        return first.matches("[0-9a-f]{64}") ? first : null;
    }

    public static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The running app's Maven version, from the jar's {@code pom.properties}; {@code null} when unknown. */
    public static String currentVersion() {
        try (InputStream in = UpgradeSupport.class.getResourceAsStream(
                "/META-INF/maven/org.hashtagcms/hashtagcms-app/pom.properties")) {
            if (in != null) {
                Properties p = new Properties();
                p.load(in);
                return p.getProperty("version");
            }
        } catch (IOException ignored) {
            // fall through
        }
        return UpgradeSupport.class.getPackage().getImplementationVersion();
    }
}
