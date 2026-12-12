package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The admin can live under any prefix ({@code htcms.admin.prefix}), so no admin template may write {@code /admin/...}
 * into a link: it builds it from {@code ${adminPrefix}} instead.
 */
class AdminPrefixTemplatesTest {

    private static final Pattern HARDCODED = Pattern.compile("@\\{/admin[/}]|[\"'`](/hashtag-cms)?/admin/");

    @Test
    void no_template_hardcodes_the_admin_prefix() throws IOException {
        Path root = Path.of("src/main/resources/templates");
        List<String> offenders;
        try (Stream<Path> files = Files.walk(root)) {
            offenders = files.filter(p -> p.toString().endsWith(".html"))
                    .filter(p -> {
                        try {
                            return HARDCODED.matcher(Files.readString(p)).find();
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    })
                    .map(p -> root.relativize(p).toString())
                    .toList();
        }
        assertThat(offenders).isEmpty();
    }
}
