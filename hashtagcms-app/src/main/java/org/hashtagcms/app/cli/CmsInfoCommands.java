package org.hashtagcms.app.cli;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.stereotype.Component;

import java.util.Comparator;

/**
 * Informational CLI commands — the Java counterparts of the PHP
 * {@code cms:version} and {@code cms:showInstructions} artisan commands.
 * Run via the {@code ./htcms} wrapper, e.g. {@code ./htcms cms:version}.
 */
@Component
public class CmsInfoCommands {

    @Value("${htcms.admin.version:dev}")
    private String version;

    private final ObjectProvider<CommandRegistry> registryProvider;

    public CmsInfoCommands(ObjectProvider<CommandRegistry> registryProvider) {
        this.registryProvider = registryProvider;
    }

    @Command(name = "cms:help", alias = "cms", description = "[#CMS]: Display help about available commands", group = "HashtagCMS")
    public String help(@Argument(index = 0, description = "The command to obtain help for") String command) {
        if (command != null && !command.isBlank()) {
            return "Run: ./htcms " + command.trim() + " --help";
        }
        CommandRegistry registry = registryProvider.getIfAvailable();
        if (registry == null) {
            return "No help available.";
        }
        StringBuilder out = new StringBuilder("HashtagCMS commands (./htcms <command> --help for options):\n");
        registry.getCommands().stream()
                .filter(c -> c.getName() != null && c.getName().startsWith("cms:"))
                .sorted(Comparator.comparing(org.springframework.shell.core.command.Command::getName))
                .forEach(c -> out.append(String.format("  %-40s %s%n", c.getName(),
                        c.getDescription() == null ? "" : c.getDescription().replace("[#CMS]: ", ""))));
        return out.toString();
    }

    @Command(name = "cms:version", group = "HashtagCMS", description = "[#CMS]: Display the version of Hashtag CMS")
    public String version() {
        return "Hashtag CMS (Java) — version " + version;
    }

    @Command(name = "cms:showInstructions", group = "HashtagCMS", description = "[#CMS]: Show installation instructions to the user")
    public String showInstructions() {
        return """
                Hashtag CMS — getting started
                ------------------------------
                1. Configure the database in application.properties (and the
                   config/hashtagcms*.properties files). Redis is optional: REDIS_ENABLED=true.
                2. Ensure the schema/seed data is present (Flyway or an imported dump).
                3. Start the web app:      java -jar hashtagcms-app.jar
                4. Admin panel:            <context-path><admin-prefix>, default /hashtag-cms/admin
                5. CLI (this tool):        ./htcms cms:help   (lists all cms:* commands)

                Common commands:
                  ./htcms cms:user-password <email> <password>   reset a user's password
                  ./htcms cms:module                             create an admin module (wizard)
                  ./htcms cms:register-modules-from-view-folder  register frontend modules from a theme
                  ./htcms cms:version-bump [--fe|--be]           bump the ?v= asset version after a release
                """;
    }
}
