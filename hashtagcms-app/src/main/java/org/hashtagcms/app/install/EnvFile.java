package org.hashtagcms.app.install;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Minimal {@code .env} editor: replaces {@code KEY=...} lines in place and appends missing keys. */
public final class EnvFile {

    private EnvFile() { }

    /** Returns the updated content; keys keep their position, new keys go at the end. */
    public static String update(String content, Map<String, String> values) {
        List<String> lines = new ArrayList<>(content == null || content.isEmpty()
                ? List.of() : List.of(content.split("\\R", -1)));
        Map<String, String> pending = new LinkedHashMap<>(values);
        for (int i = 0; i < lines.size(); i++) {
            for (Map.Entry<String, String> e : values.entrySet()) {
                if (Pattern.compile("^\\s*" + Pattern.quote(e.getKey()) + "\\s*=").matcher(lines.get(i)).find()) {
                    lines.set(i, e.getKey() + "=" + e.getValue());
                    pending.remove(e.getKey());
                }
            }
        }
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) lines.remove(lines.size() - 1);
        pending.forEach((k, v) -> lines.add(k + "=" + v));
        return String.join("\n", lines) + "\n";
    }

    public static void update(Path file, Map<String, String> values) throws IOException {
        String content = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
        Files.writeString(file, update(content, values), StandardCharsets.UTF_8);
    }
}
