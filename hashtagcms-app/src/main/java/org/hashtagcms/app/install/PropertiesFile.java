package org.hashtagcms.app.install;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal editor for {@code config/application.properties}: replaces {@code key=...} (or {@code key: ...}) lines in
 * place, keeps comments and other keys, and appends missing keys at the end.
 */
public final class PropertiesFile {

    /** Your settings file, next to the jars: Spring Boot reads {@code config/application.properties} at startup. */
    public static final String DEFAULT_PATH = "config/application.properties";

    private PropertiesFile() { }

    /**
     * The file the CLI writes to: {@code htcms.config-file} when the {@code ./cms} / {@code ./htcms} scripts set it
     * (the project's {@code config/application.properties}), else {@code config/application.properties} in the current folder.
     */
    public static Path defaultFile() {
        String configured = System.getProperty("htcms.config-file");
        return Path.of(configured != null && !configured.isBlank() ? configured : DEFAULT_PATH);
    }

    /** Returns the updated content; keys keep their position, new keys go at the end. */
    public static String update(String content, Map<String, String> values) {
        List<String> lines = new ArrayList<>(content == null || content.isEmpty()
                ? List.of() : List.of(content.split("\\R", -1)));
        Map<String, String> pending = new LinkedHashMap<>(values);
        for (int i = 0; i < lines.size(); i++) {
            for (Map.Entry<String, String> e : values.entrySet()) {
                if (keyLine(e.getKey()).matcher(lines.get(i)).find()) {
                    lines.set(i, e.getKey() + "=" + e.getValue());
                    pending.remove(e.getKey());
                }
            }
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
        pending.forEach((k, v) -> lines.add(k + "=" + v));
        return String.join("\n", lines) + "\n";
    }

    /** Updates the file, creating it (and its folder) when it does not exist yet. */
    public static void update(Path file, Map<String, String> values) throws IOException {
        String content = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(file, update(content, values), StandardCharsets.UTF_8);
    }

    /** Whether an uncommented line sets the key. */
    public static boolean contains(String content, String key) {
        return content != null && Pattern.compile("(?m)^\\s*" + Pattern.quote(key) + "\\s*[=:]").matcher(content).find();
    }

    /** The value of the last uncommented line for the key (quotes around it removed), or "" when there is none. */
    public static String value(String content, String key) {
        Matcher m = Pattern.compile("(?m)^\\s*" + Pattern.quote(key) + "\\s*[=:]\\s*(.*?)\\s*$").matcher(content == null ? "" : content);
        String value = "";
        while (m.find()) value = m.group(1);
        if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"") || value.startsWith("'") && value.endsWith("'"))) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static Pattern keyLine(String key) {
        return Pattern.compile("^\\s*" + Pattern.quote(key) + "\\s*[=:]");
    }
}
