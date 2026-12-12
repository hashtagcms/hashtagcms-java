package org.hashtagcms.app.cli;

import org.hashtagcms.app.install.PropertiesFile;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * PHP: {@code cms:version-bump}. Bumps the asset versions that are added to CSS, JS and image
 * URLs as {@code ?v=}, so browsers and CDNs fetch the new files after a release:
 * <ul>
 *   <li>{@code htcms.frontend.version} (PHP {@code FE_RESOURCE_VERSION}): theme assets, {@code %{version}%}
 *       and {@code h.css()/h.js()/h.image()/h.asset()}</li>
 *   <li>{@code htcms.admin.version} (PHP {@code BE_RESOURCE_VERSION}): admin assets, {@code #adminAssets.asset()}</li>
 * </ul>
 * The values are written to {@code config/application.properties}; the running app reads them at start-up,
 * so restart it afterwards ({@code ./htcms restart}).
 *
 * <p>Example: {@code ./htcms cms:version-bump}, {@code ./htcms cms:version-bump --fe --set 3.1.2}</p>
 */
@Component
public class CmsVersionCommands {

    static final String FE_KEY = "htcms.frontend.version";
    static final String BE_KEY = "htcms.admin.version";
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,40}");

    @Command(name = "cms:version-bump", description = "[#CMS]: Bump the frontend and/or admin asset version (?v=) so browsers fetch new CSS and JS", group = "HashtagCMS")
    public String versionBump(
            @Option(longName = "fe", description = "Bump only the frontend asset version (htcms.frontend.version)", defaultValue = "false") boolean fe,
            @Option(longName = "be", description = "Bump only the admin asset version (htcms.admin.version)", defaultValue = "false") boolean be,
            @Option(longName = "set", description = "Use this value instead of the current date and time (letters, digits, dot, dash, underscore)") String set,
            @Option(longName = "show", description = "Only show the current versions", defaultValue = "false") boolean show,
            @Option(longName = "config-file", description = "The properties file to update (default: config/application.properties)") String configFile) {
        Path env = configFile == null || configFile.isBlank() ? PropertiesFile.defaultFile() : Path.of(configFile);
        String content;
        try {
            content = Files.exists(env) ? Files.readString(env, StandardCharsets.UTF_8) : "";
        } catch (Exception e) {
            return "Could not read " + env + ": " + e.getMessage();
        }

        if (show) {
            return FE_KEY + "=" + currentValue(content, FE_KEY) + "\n" + BE_KEY + "=" + currentValue(content, BE_KEY);
        }
        if (set != null && !isValidVersion(set)) {
            return "The version may only contain letters, digits, \".\", \"-\" and \"_\" (at most 40 characters).";
        }

        Map<String, String> values = new LinkedHashMap<>();
        StringBuilder out = new StringBuilder();
        for (String key : new String[] {FE_KEY, BE_KEY}) {
            boolean wanted = FE_KEY.equals(key) ? (fe || !be) : (be || !fe);
            if (!wanted) continue;
            String current = currentValue(content, key);
            String next = set != null ? set : nextVersion(current, LocalDateTime.now());
            values.put(key, next);
            out.append(key).append(": ").append(current.isEmpty() ? "(none)" : current).append(" -> ").append(next).append('\n');
        }
        try {
            PropertiesFile.update(env, values);
        } catch (Exception e) {
            return "Could not update " + env + ": " + e.getMessage();
        }
        return out.append("Updated ").append(env.toAbsolutePath())
                .append(". Restart the app (./htcms restart) to use the new version.").toString();
    }

    /** The current date and time (ddMMyyyyHHmm, as the shipped defaults); with seconds if that is the current value. */
    static String nextVersion(String current, LocalDateTime now) {
        String next = now.format(DateTimeFormatter.ofPattern("ddMMyyyyHHmm"));
        return next.equals(current) ? now.format(DateTimeFormatter.ofPattern("ddMMyyyyHHmmss")) : next;
    }

    static boolean isValidVersion(String value) {
        return value != null && VALID.matcher(value).matches();
    }

    /** The value of an uncommented {@code key=value} line, or "" when there is none. */
    static String currentValue(String content, String key) {
        return PropertiesFile.value(content, key);
    }
}
