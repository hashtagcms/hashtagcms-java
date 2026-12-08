package org.hashtagcms.core.install;

import org.hashtagcms.core.repo.jparepos.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Runs {@code cms:install} in an app built on the HashtagCMS modules (see {@link CmsCommandEnvironmentPostProcessor}),
 * prints the report and exits: 0 when the install completed, 1 otherwise. The options are those of the bundle's
 * {@code cms:install}, written {@code --name value} or {@code --name=value}.
 */
@Component
@ConditionalOnProperty(name = CmsCommandEnvironmentPostProcessor.COMMAND_PROPERTY,
        havingValue = CmsCommandEnvironmentPostProcessor.INSTALL)
public class CmsInstallRunner implements ApplicationRunner {

    /** Options that take no value. */
    static final List<String> FLAGS = List.of("schema-only", "force");

    private final ConfigurableApplicationContext context;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${htcms.admin.app-url:${APP_URL:}}")
    private String appUrl = "";

    /** The port the app serves on normally (its web server is off for the command). */
    @Value("${server.port:8080}")
    private int serverPort = 8080;

    public CmsInstallRunner(ConfigurableApplicationContext context, DataSource dataSource, ObjectMapper objectMapper,
                            UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.context = context;
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        Map<String, String> o = parse(args.getSourceArgs());
        String report = new CmsInstaller(dataSource, objectMapper, userRepository, context, passwordEncoder,
                appUrl, serverPort).install(new CmsInstaller.Options(
                o.getOrDefault("langs", "en"), o.containsKey("schema-only"), o.containsKey("force"),
                o.get("admin-email"), o.get("admin-password"), o.getOrDefault("admin-name", "Admin"),
                o.get("site-name"), o.get("site-title"), o.get("site-domain"), o.get("site-context")));
        System.out.println(report);
        int code = report.endsWith("Install complete.") || report.endsWith("Done (schema only; seeding skipped).") ? 0 : 1;
        System.exit(SpringApplication.exit(context, () -> code));
    }

    /** {@code --name value}, {@code --name=value} and the flags; anything before the first option is ignored. */
    static Map<String, String> parse(String[] args) {
        Map<String, String> out = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) continue;
            String name = a.substring(2);
            int eq = name.indexOf('=');
            if (eq >= 0) {
                out.put(name.substring(0, eq), name.substring(eq + 1));
            } else if (FLAGS.contains(name)) {
                out.put(name, "true");
            } else if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
                out.put(name, args[++i]);
            } else {
                out.put(name, "");
            }
        }
        return out;
    }
}
