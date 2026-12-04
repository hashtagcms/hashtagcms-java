package hashtag.cms.app.cli;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.shell.standard.ShellComponent;
import org.springframework.shell.standard.ShellMethod;
import org.springframework.shell.standard.ShellOption;
import org.springframework.shell.standard.commands.Help;

import java.io.IOException;

/**
 * Informational CLI commands — the Java counterparts of the PHP
 * {@code cms:version} and {@code cms:showInstructions} artisan commands.
 * Run via the {@code ./htcms} wrapper, e.g. {@code ./htcms cms:version}.
 */
@ShellComponent
public class CmsInfoCommands {

    @Value("${htcms.admin.version:dev}")
    private String version;

    private final ObjectProvider<Help> helpProvider;

    public CmsInfoCommands(ObjectProvider<Help> helpProvider) {
        this.helpProvider = helpProvider;
    }

    @ShellMethod(key = {"cms:help", "cms"}, value = "[#CMS]: Display help about available commands")
    public CharSequence help(
            @ShellOption(defaultValue = ShellOption.NULL, value = {"-C", "--command"}, help = "The command to obtain help for.", arity = Integer.MAX_VALUE)
            String[] command) throws IOException {
        Help help = helpProvider.getIfAvailable();
        if (help != null) {
            if (command == null || command.length == 0 || (command.length == 1 && (command[0] == null || command[0].isBlank()))) {
                return help.help(null);
            }
            return help.help(command);
        }
        return "No help available.";
    }

    @ShellMethod(key = "cms:version", value = "[#CMS]: Display the version of Hashtag CMS")
    public String version() {
        return "Hashtag CMS (Java) — version " + version;
    }

    @ShellMethod(key = "cms:showInstructions", value = "[#CMS]: Show installation instructions to the user")
    public String showInstructions() {
        return """
                Hashtag CMS — getting started
                ------------------------------
                1. Configure the database + Redis in application.properties (and the
                   config/hashtagcms*.properties files).
                2. Ensure the schema/seed data is present (Flyway or an imported dump).
                3. Start the web app:      java -jar hashtagcms-app.jar
                4. Admin panel:            /hashtag-cms/admin
                5. CLI (this tool):        ./htcms cms:help   (lists all cms:* commands)

                Common commands:
                  ./htcms cms:user-password <email> <password>   reset a user's password
                  ./htcms cms:module                             create an admin module (wizard)
                  ./htcms cms:register-modules-from-view-folder  register frontend modules from a theme
                """;
    }
}
