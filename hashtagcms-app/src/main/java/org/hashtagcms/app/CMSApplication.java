package org.hashtagcms.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.support.SpringBootServletInitializer;

import java.util.Map;

/**
 * Runnable bundle that turns the HashtagCMS Enterprise modules into a turnkey
 * application. Each module (core, api, admin, frontend) self-wires via its own
 * Spring Boot auto-configuration (entity/repo scanning and component scanning), so no broad {@code @ComponentScan}/{@code @EntityScan}
 * is needed here — {@code @SpringBootApplication} enables auto-configuration and
 * scans only this app package for bundle-specific config (e.g. URL prefixes).
 *
 * <p><b>Two run modes</b> (mirrors Laravel's split of {@code artisan} vs the web
 * entrypoint):
 * <ul>
 *   <li><b>web</b> — {@code java -jar app.jar} boots the embedded server as usual;</li>
 *   <li><b>cli</b> — {@code java -jar app.jar cms:&lt;command&gt; ...} runs a Spring Shell
 *       command with the web server disabled, then exits. Use the {@code ./htcms}
 *       wrapper script as the {@code php artisan} equivalent.</li>
 * </ul>
 * The interactive Spring Shell REPL is always disabled; commands run one-shot from args.
 */
@SpringBootApplication
public class CMSApplication extends SpringBootServletInitializer {

    @Override
    protected SpringApplicationBuilder configure(SpringApplicationBuilder application) {
        return application.sources(CMSApplication.class);
    }

    /** A CLI invocation is any run whose first argument is a {@code cms:*} command (or {@code help}, {@code --help}, {@code -h}). */
    static boolean isCliInvocation(final String[] args) {
        if (args == null || args.length == 0) {
            return false;
        }
        String first = args[0];
        return first.startsWith("cms:") || first.equals("help") || first.equals("cms")
                || first.equals("--help") || first.equals("-h");
    }

    public static void main(final String[] args) {
        String[] effectiveArgs = args;
        if (args != null && args.length > 0) {
            String first = args[0];
            if (first.equals("--help") || first.equals("-h") || first.equals("cms")) {
                effectiveArgs = args.clone();
                effectiveArgs[0] = "cms:help";
            }
        }
        SpringApplication app = new SpringApplication(CMSApplication.class);
        if (isCliInvocation(effectiveArgs)) {
            // CLI mode: no web server, quiet startup so command output is clean, run & exit.
            System.setProperty("logging.level.root", "ERROR");
            System.setProperty("logging.level.org.springframework", "ERROR");
            System.setProperty("logging.level.org.springframework.web", "ERROR");
            System.setProperty("logging.level.org.hibernate", "ERROR");
            System.setProperty("logging.level.org.jline", "ERROR");
            System.setProperty("logging.level.org.hashtagcms", "WARN");
            System.setProperty("spring.jpa.show-sql", "false");
            app.setWebApplicationType(WebApplicationType.NONE);
            app.setLogStartupInfo(false);
            app.setBannerMode(org.springframework.boot.Banner.Mode.OFF);
            app.setDefaultProperties(Map.of(
                    "spring.shell.interactive.enabled", "false"));
        } else {
            // Web mode: no shell at all. Spring Shell 4 would otherwise start its
            // non-interactive runner and log an error because no command was given.
            app.setDefaultProperties(Map.of(
                    "spring.shell.interactive.enabled", "false",
                    "spring.autoconfigure.exclude",
                    "org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration"));
        }
        app.run(effectiveArgs);
    }
}
